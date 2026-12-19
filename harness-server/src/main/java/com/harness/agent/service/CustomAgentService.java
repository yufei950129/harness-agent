package com.harness.agent.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harness.agent.service.GlobalModelService;
import com.harness.agent.config.HarnessProperties;
import com.harness.agent.kernel.AgentFactory;
import com.harness.agent.kernel.HarnessConfig;
import com.harness.agent.kernel.SvgDiagramPrompt;
import com.harness.agent.mcp.McpConfigChangedEvent;
import com.harness.agent.service.McpConfigService;
import com.harness.agent.skill.SkillConfigChangedEvent;
import com.harness.agent.service.SkillConfigService;
import com.harness.agent.spi.HarnessMode;
import com.harness.agent.spi.ModelConfig;
import com.harness.agent.spi.WorkspacePermission;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.middleware.MiddlewareBase;
import io.agentscope.core.model.Model;
import io.agentscope.core.permission.PermissionContextState;
import io.agentscope.core.skill.repository.AgentSkillRepository;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.memory.compaction.CompactionConfig;
import io.agentscope.harness.agent.tools.ToolsConfig;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import com.harness.agent.agent.AgentOutputFormat;
import com.harness.agent.agent.SubagentSpec;
import com.harness.agent.entity.CustomAgentEntity;
import com.harness.agent.repository.CustomAgentRepo;

/** 管理自定义智能体，并将其构建为 AgentScope {@link HarnessAgent}。 */
@Service
public class CustomAgentService {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(CustomAgentService.class);

    /** 自定义智能体仓库。 */
    private final CustomAgentRepo repo;
    /** Agent 组装工厂。 */
    private final AgentFactory agentFactory;
    /** Harness 全局配置。 */
    private final HarnessProperties properties;
    /** MCP 配置服务。 */
    private final McpConfigService mcpConfigService;
    /** 技能配置服务。 */
    private final SkillConfigService skillConfigService;
    /** 全局模型配置服务。 */
    private final GlobalModelService globalModel;
    /** 宽松模式的 JSON 序列化器。 */
    private final ObjectMapper mapper =
            new ObjectMapper()
                    .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    /** 已构建智能体缓存，按 ID 隔离。 */
    private final ConcurrentMap<Long, HarnessAgent> agentCache = new ConcurrentHashMap<>();

    /** 注入智能体配置与构建相关依赖。 */
    public CustomAgentService(
            CustomAgentRepo repo,
            AgentFactory agentFactory,
            HarnessProperties properties,
            McpConfigService mcpConfigService,
            SkillConfigService skillConfigService,
            GlobalModelService globalModel) {
        this.repo = repo;
        this.agentFactory = agentFactory;
        this.properties = properties;
        this.mcpConfigService = mcpConfigService;
        this.skillConfigService = skillConfigService;
        this.globalModel = globalModel;
    }

    /** 返回全部自定义智能体。 */
    public List<CustomAgentEntity> list() {
        return repo.findAllByOrderByIdAsc();
    }

    /** 创建自定义智能体。 */
    public CustomAgentEntity create(Map<String, Object> request) {
        CustomAgentEntity entity = new CustomAgentEntity();
        apply(entity, request);
        entity.setCreatedAt(Instant.now());
        return repo.save(entity);
    }

    /** 更新自定义智能体。 */
    public CustomAgentEntity update(Long id, Map<String, Object> request) {
        CustomAgentEntity entity = require(id);
        apply(entity, request);
        CustomAgentEntity saved = repo.save(entity);
        // 子智能体可能引用其他智能体，任一配置变更后统一失效缓存。
        agentCache.clear();
        return saved;
    }

    /** 删除自定义智能体。 */
    public void delete(Long id) {
        agentCache.clear();
        repo.deleteById(id);
    }

    /** 按 ID 查询自定义智能体。 */
    public CustomAgentEntity find(Long id) {
        return id == null ? null : repo.findById(id).orElse(null);
    }

    /** 返回缓存的 Agent，首次使用时构建。 */
    public HarnessAgent getAgent(CustomAgentEntity entity) {
        return agentCache.computeIfAbsent(entity.getId(), id -> buildAgent(entity));
    }

    /** MCP 配置变化后清空自定义智能体缓存。 */
    @EventListener
    public void onMcpConfigChanged(McpConfigChangedEvent event) {
        agentCache.clear();
    }

    /** 技能集合或启用状态变化后清空自定义智能体缓存。 */
    @EventListener
    public void onSkillConfigChanged(SkillConfigChangedEvent event) {
        agentCache.clear();
    }

    /** 统一模型配置变化后清空自定义智能体缓存。 */
    @EventListener
    public void onGlobalModelConfigChanged(GlobalModelConfigChangedEvent event) {
        agentCache.clear();
    }

    /** 测试自定义智能体。 */
    public String test(Long id, String message) {
        CustomAgentEntity entity = require(id);
        HarnessAgent agent = getAgent(entity);
        RuntimeContext ctx =
                RuntimeContext.builder().sessionId("agent-test-" + id).userId("system").build();
        Msg result =
                agent.call(new UserMessage(message), ctx)
                        .timeout(Duration.ofMinutes(10))
                        .onErrorMap(
                                TimeoutException.class,
                                error ->
                                        new ResponseStatusException(
                                                HttpStatus.GATEWAY_TIMEOUT,
                                                "智能体测试超过 10 分钟，已停止等待",
                                                error))
                        .block();
        return result == null ? "" : result.getTextContent();
    }

    /** 构建自定义智能体对应的 HarnessAgent。 */
    public HarnessAgent buildAgent(CustomAgentEntity entity) {
        ModelConfig model = globalModel.model();
        Model resolvedModel = agentFactory.resolveModel(model);
        Toolkit toolkit = agentFactory.createToolkit(HarnessMode.STANDARD);
        PermissionContextState permission = agentFactory.resolvePermission(WorkspacePermission.FULL);

        HarnessAgent.Builder builder =
                HarnessAgent.builder()
                        .journalEnabled(false)
                        .name(entity.getName())
                        .sysPrompt(
                                AgentOutputFormat.apply(
                                        SvgDiagramPrompt.apply(entity.getSysPrompt()),
                                        entity.getOutputMode(),
                                        entity.getOutputTemplate()))
                        .model(resolvedModel)
                        .toolkit(toolkit)
                        .workspace(Paths.get(properties.getWorkspaceDir()))
                        .compaction(
                                agentFactory.compactionConfig(
                                        properties.getCompactionTrigger(),
                                        properties.getCompactionKeep(),
                                        properties.getCompactionReserved(),
                                        globalModel.compactionModel(),
                                        model))
                        .maxIters(properties.getMaxIters());
        agentFactory.configureStorage(builder, harnessConfig());
        if (permission != null) {
            builder.permissionContext(permission);
        }
        applyCapabilities(builder, entity.getSkillNames(), entity.getMcpNames());
        registerSubagents(builder, entity.getSubagents(), resolvedModel);
        for (MiddlewareBase middleware : agentFactory.getMiddlewares()) {
            builder.middleware(middleware);
        }
        return builder.build();
    }

    /**
     * 注册父智能体的子智能体。
     *
     * <p>引用已有智能体时读取它当前的模型、技能和 MCP；内联模式直接使用表单里的配置。
     * 子智能体以 leaf 方式构建，不允许继续创建子智能体，避免递归调用。</p>
     */
    private void registerSubagents(
            HarnessAgent.Builder builder,
            String json,
            Model parentModel) {
        Set<String> usedNames = new HashSet<>();
        for (SubagentSpec spec : parseSubagents(json)) {
            boolean existing = "existing".equalsIgnoreCase(spec.mode());
            CustomAgentEntity referenced = existing ? find(spec.agentId()) : null;
            if (existing && referenced == null) {
                log.warn("子智能体引用的智能体不存在: agentId={}", spec.agentId());
                continue;
            }

            String baseName =
                    firstNonBlank(
                            spec.name(),
                            referenced != null ? referenced.getName() : null,
                            "subagent-" + (usedNames.size() + 1));
            String name = uniqueName(baseName, usedNames);
            String description =
                    firstNonBlank(
                            spec.description(),
                            referenced != null ? referenced.getSysPrompt() : null,
                            name);
            final CustomAgentEntity child = referenced;
            final SubagentSpec inline = spec;
            builder.subagentFactory(
                    name,
                    description,
                    ignored ->
                            child != null
                                    ? buildReferencedSubagent(name, child, parentModel)
                                    : buildInlineSubagent(name, inline, parentModel));
        }
    }

    /** 构建引用已有自定义智能体的子智能体。 */
    private HarnessAgent buildReferencedSubagent(
            String name,
            CustomAgentEntity child,
            Model parentModel) {
        HarnessAgent.Builder builder = newSubagentBuilder(name, child.getSysPrompt(), parentModel);
        applyCapabilities(builder, child.getSkillNames(), child.getMcpNames());
        return builder.build();
    }

    /** 构建表单内联创建的子智能体。 */
    private HarnessAgent buildInlineSubagent(
            String name,
            SubagentSpec spec,
            Model parentModel) {
        String prompt =
                firstNonBlank(
                        spec.sysPrompt(),
                        spec.description(),
                        "You are a focused subagent. Complete the delegated task and return a concise result.");
        HarnessAgent.Builder builder = newSubagentBuilder(name, prompt, parentModel);
        applyCapabilities(builder, csv(spec.skillNames()), csv(spec.mcpNames()));
        return builder.build();
    }

    /** 子智能体的通用构建参数；禁用子智能体以避免递归委派。 */
    private HarnessAgent.Builder newSubagentBuilder(String name, String sysPrompt, Model model) {
        HarnessAgent.Builder builder =
                HarnessAgent.builder()
                        .journalEnabled(false)
                        .name(name)
                        .sysPrompt(SvgDiagramPrompt.apply(sysPrompt))
                        .model(model)
                        .toolkit(agentFactory.createToolkit(HarnessMode.STANDARD))
                        .workspace(Paths.get(properties.getWorkspaceDir()))
                        .compaction(
                                agentFactory.compactionConfig(
                                        properties.getCompactionTrigger(),
                                        properties.getCompactionKeep(),
                                        properties.getCompactionReserved(),
                                        globalModel.compactionModel(),
                                        null))
                        .maxIters(properties.getMaxIters())
                        .disableSubagents();
        agentFactory.configureStorage(builder, harnessConfig());
        PermissionContextState permission = agentFactory.resolvePermission(WorkspacePermission.FULL);
        if (permission != null) {
            builder.permissionContext(permission);
        }
        for (MiddlewareBase middleware : agentFactory.getMiddlewares()) {
            builder.middleware(middleware);
        }
        return builder;
    }

    /** 将技能与 MCP 配置应用到父智能体或子智能体。 */
    private void applyCapabilities(
            HarnessAgent.Builder builder, String skillCsv, String mcpCsv) {
        List<String> skills = split(skillCsv);
        if (!skills.isEmpty()) {
            List<AgentSkillRepository> repositories = skillConfigService.repositories();
            if (!repositories.isEmpty()) {
                builder.skillRepositories(repositories);
            }
            builder.enableSkills(
                    skillConfigService.enabledSelected(skills).toArray(String[]::new));
        }
        ToolsConfig mcp = mcpConfigService.toolsConfigFor(split(mcpCsv));
        if (mcp != null) {
            builder.toolsConfig(mcp);
        }
    }

    /** 构建自定义智能体共用的基础 Harness 配置。 */
    private HarnessConfig harnessConfig() {
        return new HarnessConfig(
                properties.getAgentName(),
                properties.getSysPrompt(),
                HarnessMode.STANDARD,
                globalModel.model(),
                properties.getWorkspaceDir(),
                properties.getStateDir(),
                properties.getMaxIters(),
                properties.getCompactionTrigger(),
                properties.getCompactionKeep(),
                properties.getCompactionReserved(),
                globalModel.compactionModel(),
                WorkspacePermission.FULL,
                false,
                null);
    }

    /** 生成不重复的子智能体注册名。 */
    private String uniqueName(String baseName, Set<String> usedNames) {
        String normalized = baseName == null ? "subagent" : baseName.trim();
        if (normalized.isEmpty()) normalized = "subagent";
        String candidate = normalized;
        int index = 2;
        while (!usedNames.add(candidate)) {
            candidate = normalized + "-" + index++;
        }
        return candidate;
    }

    /** 返回第一个非空字符串。 */
    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (!isBlank(value)) return value.trim();
        }
        return null;
    }

    /** 判断字符串是否为空白。 */
    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    /** 把请求数据应用到实体。 */
    private void apply(CustomAgentEntity entity, Map<String, Object> request) {
        entity.setName(str(request.get("name")));
        entity.setSysPrompt(str(request.get("sysPrompt")));
        entity.setSkillNames(csv(request.get("skillNames")));
        entity.setMcpNames(csv(request.get("mcpNames")));
        entity.setSubagents(json(request.get("subagents")));
        entity.setSubagent(Boolean.TRUE.equals(request.get("subagent")));
        entity.setOutputMode(AgentOutputFormat.normalizeMode(str(request.get("outputMode"))));
        entity.setOutputTemplate(str(request.get("outputTemplate")));

        if (entity.getName() == null || entity.getName().isBlank()) {
            throw new IllegalArgumentException("名称不能为空");
        }
        if (entity.getSysPrompt() == null || entity.getSysPrompt().isBlank()) {
            throw new IllegalArgumentException("系统提示不能为空");
        }
        if (AgentOutputFormat.HTML.equals(entity.getOutputMode())
                && entity.getOutputTemplate() == null) {
            throw new IllegalArgumentException("自定义 HTML 输出必须填写模板");
        }
    }

    /** 解析子智能体声明 JSON。 */
    private List<SubagentSpec> parseSubagents(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return mapper.readValue(json, new TypeReference<List<SubagentSpec>>() {});
        } catch (Exception e) {
            log.warn("解析子智能体配置失败: {}", e.getMessage());
            return List.of();
        }
    }

    /** 加载实体，失败时抛出 404。 */
    private CustomAgentEntity require(Long id) {
        return repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "智能体不存在"));
    }

    /** 拆分逗号分隔的字符串。 */
    private List<String> split(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (String part : csv.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return result;
    }

    /** 安全转换字符串。 */
    private String str(Object value) {
        if (value == null) {
            return null;
        }
        String s = value.toString().trim();
        return s.isEmpty() ? null : s;
    }

    /** 将列表或字符串转换为逗号分隔值。 */
    private String csv(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof List<?> list) {
            String joined = list.stream().map(String::valueOf).collect(Collectors.joining(","));
            return joined.isEmpty() ? null : joined;
        }
        String s = value.toString().trim();
        return s.isEmpty() ? null : s;
    }

    /** 将对象转换为 JSON 字符串。 */
    private String json(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String s) {
            return s.isBlank() ? null : s;
        }
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception e) {
            return null;
        }
    }
}

