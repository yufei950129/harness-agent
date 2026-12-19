package com.harness.agent.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harness.agent.entity.CustomAgentEntity;
import com.harness.agent.repository.CustomAgentRepo;
import com.harness.agent.agent.SubagentSpec;
import com.harness.agent.entity.UserEntity;
import com.harness.agent.config.HarnessProperties;
import com.harness.agent.kernel.HarnessConfig;
import com.harness.agent.repository.McpServerRepo;
import com.harness.agent.entity.McpServerEntity;
import com.harness.agent.entity.ChatSessionEntity;
import com.harness.agent.spi.HarnessMode;
import com.harness.agent.spi.ModelConfig;
import com.harness.agent.spi.WorkspacePermission;
import com.harness.agent.service.SystemPromptService;
import io.agentscope.durable.DurableJson;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.harness.agent.durable.DurableAgentDefinition;
import com.harness.agent.entity.DurableDefinitionEntity;
import com.harness.agent.repository.DurableDefinitionRepository;

/** 冻结并解析可重建 Agent 的定义快照。 */
@Service
public class DurableDefinitionService {

    /** 冻结定义仓库。 */
    private final DurableDefinitionRepository definitions;
    /** 自定义智能体仓库。 */
    private final CustomAgentRepo customAgents;
    /** MCP 服务仓库。 */
    private final McpServerRepo mcpServers;
    /** Harness 全局配置。 */
    private final HarnessProperties properties;
    /** 系统提示词服务。 */
    private final SystemPromptService promptService;
    /** JSON 序列化器。 */
    private final ObjectMapper mapper = new ObjectMapper();

    /** 注入定义冻结所需依赖。 */
    public DurableDefinitionService(
            DurableDefinitionRepository definitions,
            CustomAgentRepo customAgents,
            McpServerRepo mcpServers,
            HarnessProperties properties,
            SystemPromptService promptService) {
        this.definitions = definitions;
        this.customAgents = customAgents;
        this.mcpServers = mcpServers;
        this.properties = properties;
        this.promptService = promptService;
    }

    /** 冻结当前会话定义并返回定义版本。 */
    @Transactional
    public String freeze(UserEntity user, ChatSessionEntity session) {
        CustomAgentEntity custom =
                session.getAgentId() == null
                        ? null
                        : customAgents.findById(session.getAgentId()).orElse(null);
        if (custom != null) {
            return freezeCustom(user, custom, new HashSet<>());
        }
        DurableAgentDefinition value =
                new DurableAgentDefinition(
                        user.getUsername(),
                        session.getWorkspaceDir(),
                        "standard",
                        null,
                        properties.getAgentName(),
                        promptService.current(user),
                        HarnessMode.fromId(properties.getMode()),
                        WorkspacePermission.fromMode(session.getPermission()),
                        session.isPlanMode(),
                        session.getGoal(),
                        properties.getMaxIters(),
                        properties.getCompactionTrigger(),
                        properties.getCompactionKeep(),
                        properties.getCompactionReserved(),
                        List.of(),
                        List.of(),
                        allMcpServers(),
                        List.of());
        return persist(value);
    }

    /** 按版本解析定义，未知版本明确失败。 */
    public DurableAgentDefinition resolve(String definitionVersion) {
        DurableDefinitionEntity entity =
                definitions
                        .findById(definitionVersion)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.CONFLICT,
                                                "Durable Agent 定义不存在: " + definitionVersion));
        try {
            return mapper.readValue(
                    entity.getCanonicalJson(), new TypeReference<DurableAgentDefinition>() {});
        } catch (Exception error) {
            throw new IllegalStateException(
                    "无法解析 Durable Agent 定义 " + definitionVersion, error);
        }
    }

    /** 从 Session 元数据读取定义版本。 */
    public String definitionVersion(com.fasterxml.jackson.databind.JsonNode metadata) {
        String version =
                metadata == null
                        ? null
                        : metadata.path(DurableSessionService.METADATA_DEFINITION_VERSION).asText(null);
        if (version == null || version.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Durable Session 缺少定义版本");
        }
        return version;
    }

    /** 把冻结定义转换为普通 Harness 配置；模型由运行时统一注入。 */
    public HarnessConfig harnessConfig(
            DurableAgentDefinition value, ModelConfig model, String compactionModel) {
        return new HarnessConfig(
                value.name(),
                value.sysPrompt(),
                value.mode(),
                model,
                value.workspaceDir() == null || value.workspaceDir().isBlank()
                        ? properties.getWorkspaceDir()
                        : value.workspaceDir(),
                properties.getStateDir(),
                value.maxIters(),
                value.compactionTrigger(),
                value.compactionKeep(),
                value.compactionReserved(),
                compactionModel,
                value.permission(),
                value.planMode(),
                value.goal());
    }

    /** 冻结自定义智能体定义，递归处理子智能体并检测循环引用。 */
    private String freezeCustom(
            UserEntity owner, CustomAgentEntity agent, Set<Long> visiting) {
        if (!visiting.add(agent.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "自定义智能体存在循环引用: " + agent.getName());
        }
        List<DurableAgentDefinition.DurableSubagentDefinition> subagents = new ArrayList<>();
        for (SubagentSpec spec : parseSubagents(agent.getSubagents())) {
            CustomAgentEntity referenced =
                    "existing".equalsIgnoreCase(spec.mode()) && spec.agentId() != null
                            ? customAgents.findById(spec.agentId()).orElse(null)
                            : null;
            String name =
                    firstNonBlank(
                            spec.name(),
                            referenced == null ? null : referenced.getName(),
                            "subagent-" + (subagents.size() + 1));
            List<String> skills =
                    referenced != null
                            ? split(referenced.getSkillNames())
                            : spec.skillNames() == null ? List.of() : spec.skillNames();
            List<String> mcps =
                    referenced != null
                            ? split(referenced.getMcpNames())
                            : spec.mcpNames() == null ? List.of() : spec.mcpNames();
            subagents.add(
                    new DurableAgentDefinition.DurableSubagentDefinition(
                            referenced == null ? null : referenced.getId(),
                            name,
                            firstNonBlank(
                                    spec.description(),
                                    referenced == null ? null : referenced.getSysPrompt(),
                                    name),
                            firstNonBlank(
                                    spec.sysPrompt(),
                                    referenced == null ? null : referenced.getSysPrompt(),
                                    spec.description(),
                                    name),
                            skills,
                            mcps,
                            freezeMcp(mcps)));
        }
        DurableAgentDefinition value =
                new DurableAgentDefinition(
                        owner.getUsername(),
                        properties.getWorkspaceDir(),
                        "custom",
                        agent.getId(),
                        agent.getName(),
                        agent.getSysPrompt(),
                        HarnessMode.STANDARD,
                        WorkspacePermission.FULL,
                        false,
                        null,
                        properties.getMaxIters(),
                        properties.getCompactionTrigger(),
                        properties.getCompactionKeep(),
                        properties.getCompactionReserved(),
                        split(agent.getSkillNames()),
                        split(agent.getMcpNames()),
                        freezeMcp(split(agent.getMcpNames())),
                        subagents);
        visiting.remove(agent.getId());
        return persist(value);
    }

    /** 计算定义哈希版本并持久化快照。 */
    private String persist(DurableAgentDefinition value) {
        java.util.Map<String, Object> frozen = new java.util.LinkedHashMap<>();
        frozen.put("ownerUsername", value.ownerUsername());
        frozen.put("workspaceDir", value.workspaceDir());
        frozen.put("kind", value.kind());
        frozen.put("agentId", value.agentId());
        frozen.put("name", value.name());
        frozen.put("sysPrompt", value.sysPrompt());
        frozen.put("mode", value.mode());
        frozen.put("permission", value.permission());
        frozen.put("planMode", value.planMode());
        frozen.put("goal", value.goal());
        frozen.put("maxIters", value.maxIters());
        frozen.put("compactionTrigger", value.compactionTrigger());
        frozen.put("compactionKeep", value.compactionKeep());
        frozen.put("compactionReserved", value.compactionReserved());
        frozen.put("skillNames", value.skillNames());
        frozen.put("mcpNames", value.mcpNames());
        frozen.put("mcpServers", value.mcpServers());
        frozen.put("subagents", value.subagents());
        String version = DurableJson.hash(frozen);
        DurableDefinitionEntity existing = definitions.findById(version).orElse(null);
        if (existing == null) {
            try {
                DurableDefinitionEntity entity = new DurableDefinitionEntity();
                entity.setDefinitionVersion(version);
                entity.setKind(value.kind());
                entity.setCanonicalJson(mapper.writeValueAsString(value));
                definitions.saveAndFlush(entity);
            } catch (DataIntegrityViolationException race) {
                // 另一个副本已冻结同一份内容，版本相同即可复用。
            } catch (Exception error) {
                throw new IllegalStateException("冻结 Durable Agent 定义失败", error);
            }
        }
        return version;
    }

    /** 返回全部可用的默认 MCP 服务声明。 */
    private List<DurableAgentDefinition.DurableMcpServer> allMcpServers() {
        return mcpServers.findAllByOrderByIdAsc().stream()
                .filter(this::usable)
                .filter(McpServerEntity::isDefaultTool)
                .map(this::toMcp)
                .toList();
    }

    /** 按名称冻结可用 MCP 服务声明。 */
    private List<DurableAgentDefinition.DurableMcpServer> freezeMcp(List<String> names) {
        if (names.isEmpty()) return List.of();
        Set<String> wanted = new HashSet<>(names);
        return mcpServers.findAllByOrderByIdAsc().stream()
                .filter(server -> wanted.contains(server.getName()))
                .filter(this::usable)
                .map(this::toMcp)
                .toList();
    }

    /** 判断 MCP 服务是否启用且地址有效。 */
    private boolean usable(McpServerEntity entity) {
        if (!entity.isEnabled()) {
            return false;
        }
        String url = entity.getUrl();
        return url == null || !url.toLowerCase(java.util.Locale.ROOT).contains("example.com");
    }

    /** 实体转冻结 MCP 声明。 */
    private DurableAgentDefinition.DurableMcpServer toMcp(McpServerEntity entity) {
        return new DurableAgentDefinition.DurableMcpServer(
                entity.getName(),
                entity.getTransport(),
                entity.getCommand(),
                split(entity.getArgs()),
                entity.getUrl(),
                split(entity.getEnableTools()),
                entity.getHeaders());
    }

    /** 解析子智能体配置 JSON。 */
    private List<SubagentSpec> parseSubagents(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            return mapper.readValue(json, new TypeReference<List<SubagentSpec>>() {});
        } catch (Exception error) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "子智能体配置格式错误", error);
        }
    }

    /** 逗号分隔字符串转不可变列表。 */
    private static List<String> split(String csv) {
        if (csv == null || csv.isBlank()) return List.of();
        List<String> result = new ArrayList<>();
        for (String value : csv.split(",")) {
            String trimmed = value.trim();
            if (!trimmed.isEmpty()) result.add(trimmed);
        }
        return List.copyOf(result);
    }

    /** 返回第一个非空字符串。 */
    private static String firstNonBlank(String... values) {
        for (String value : values) if (value != null && !value.isBlank()) return value;
        return "";
    }
}

