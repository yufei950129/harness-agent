package com.harness.agent.durable;

import com.harness.agent.agent.AgentOutputFormat;
import com.harness.agent.repository.CustomAgentRepo;
import com.harness.agent.entity.UserEntity;
import com.harness.agent.repository.UserRepository;
import com.harness.agent.service.GlobalModelService;
import com.harness.agent.config.HarnessProperties;
import com.harness.agent.kernel.AgentFactory;
import com.harness.agent.kernel.HarnessConfig;
import com.harness.agent.service.SkillConfigService;
import com.harness.agent.spi.HarnessMode;
import com.harness.agent.spi.ModelConfig;
import com.harness.agent.spi.WorkspacePermission;
import io.agentscope.durable.agentscope.AgentScopeAdapter;
import io.agentscope.durable.DurableRuntime.HarnessModule;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.subagent.SubagentDeclaration;
import io.agentscope.harness.agent.tools.McpServerConfig;
import io.agentscope.harness.agent.tools.ToolsConfig;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import com.harness.agent.service.DurableDefinitionService;

/** 从冻结定义重建 Durable Agent，绝不复用普通 Agent 缓存。 */
@Component
public class DurableAgentFactory {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(DurableAgentFactory.class);

    /** 普通 Agent 组装工厂。 */
    private final AgentFactory agentFactory;
    /** 冻结定义服务。 */
    private final DurableDefinitionService definitions;
    /** Harness 全局配置。 */
    private final HarnessProperties properties;
    /** 用户数据仓库。 */
    private final UserRepository users;
    /** 全局模型配置服务。 */
    private final GlobalModelService globalModel;
    /** 技能配置服务。 */
    private final SkillConfigService skillConfig;
    /** 自定义智能体仓库。 */
    private final CustomAgentRepo customAgents;
    /** Durable 轮次之间共享的 MCP 连接与工具定义。 */
    private final SharedMcpToolkitRegistry sharedMcp;

    /** 注入 Agent 构建与定义相关依赖。 */
    public DurableAgentFactory(
            AgentFactory agentFactory,
            DurableDefinitionService definitions,
            HarnessProperties properties,
            UserRepository users,
            GlobalModelService globalModel,
            SkillConfigService skillConfig,
            CustomAgentRepo customAgents,
            SharedMcpToolkitRegistry sharedMcp) {
        this.agentFactory = agentFactory;
        this.definitions = definitions;
        this.properties = properties;
        this.users = users;
        this.globalModel = globalModel;
        this.skillConfig = skillConfig;
        this.customAgents = customAgents;
        this.sharedMcp = sharedMcp;
    }

    /** 构建 Durable 适配器工厂。 */
    public AgentScopeAdapter adapter(
            String ownerUsername, String definitionVersion, DurableAgentDefinition definition) {
        return AgentScopeAdapter.forHarness(
                        binding ->
                                builder(
                                        requireUser(ownerUsername),
                                        definition,
                                        binding.workspace(),
                                        definitionVersion),
                        List.of())
                .withThinking(new AgentScopeAdapter.ThinkingPolicy(true, true));
    }

    /** 兼容未携带版本号的旧调用；缓存仍由配置指纹隔离。 */
    public AgentScopeAdapter adapter(
            String ownerUsername, DurableAgentDefinition definition) {
        return adapter(ownerUsername, "unversioned", definition);
    }

    /** 为包含子智能体的定义注册 AsyncSubagent、Job route 与子 Thread 执行器。 */
    public HarnessModule subagentModule(
            String definitionVersion, DurableAgentDefinition definition) {
        UserEntity user = requireUser(definition.ownerUsername());
        String harnessName = "harness-agent-" + definitionVersion;
        HarnessAgent.Definition root =
                HarnessAgent.definition(
                                harnessName,
                                definitionVersion,
                                () -> builder(user, definition, null, definitionVersion))
                        .subagents(
                                definition.subagents().stream()
                                        .map(
                                                child ->
                                                        SubagentDeclaration.async(
                                                                child.name(),
                                                                child.description(),
                                                                () ->
                                                                        childBuilder(
                                                                                user,
                                                                                child,
                                                                                definitionVersion)))
                                        .toList());
        return AgentScopeAdapter.forHarness(root);
    }

    /** 校验并返回定义归属用户。 */
    private UserEntity requireUser(String username) {
        return users
                .findByUsername(username)
                .orElseThrow(
                        () ->
                                new IllegalStateException(
                                        "Durable Agent owner is unavailable: " + username));
    }

    /** 按冻结定义构建主 Agent Builder。 */
    private HarnessAgent.Builder builder(
            UserEntity user,
            DurableAgentDefinition definition,
            io.agentscope.durable.agentscope.DurableWorkspaceStore workspace,
            String definitionVersion) {
        DurableAgentDefinition effective = definition;
        if (definition.agentId() != null) {
            DurableAgentDefinition base = effective;
            effective =
                    customAgents
                            .findById(definition.agentId())
                            .map(
                                    agent ->
                                            base.withSysPrompt(
                                                    AgentOutputFormat.apply(
                                                            base.sysPrompt(),
                                                            agent.getOutputMode(),
                                                            agent.getOutputTemplate())))
                            .orElse(base);
        }
        HarnessConfig config =
                definitions.harnessConfig(
                        effective, globalModel.model(), globalModel.compactionModel());
        List<AgentTool> sharedTools =
                sharedMcp.acquire(
                        definition.ownerUsername(),
                        definitionVersion,
                        toolsConfig(definition.mcpServers()));
        HarnessAgent.Builder builder =
                agentFactory.createDurableBuilder(
                        config, workspace, definition.skillNames().isEmpty(), sharedTools);
        applySkills(builder, definition.skillNames());
        builder.disableSubagents();
        return builder;
    }

    /** 构建子智能体 Agent Builder。 */
    private HarnessAgent.Builder childBuilder(
            UserEntity user,
            DurableAgentDefinition.DurableSubagentDefinition child,
            String definitionVersion) {
        List<AgentTool> sharedTools =
                sharedMcp.acquire(
                        user.getUsername(),
                        definitionVersion,
                        toolsConfig(child.mcpServers()));
        HarnessAgent.Builder builder =
                agentFactory
                        .createDurableBuilder(
                                configForSubagent(child),
                                null,
                                child.skillNames().isEmpty(),
                                sharedTools)
                        .disableSubagents();
        applySkills(builder, child.skillNames());
        return builder;
    }

    /** 为 Builder 应用显式选择的技能。 */
    private void applySkills(HarnessAgent.Builder builder, List<String> skills) {
        if (!skills.isEmpty()) {
            var repositories = skillConfig.repositories();
            if (!repositories.isEmpty()) {
                builder.skillRepositories(repositories);
            }
            builder.enableSkills(
                    skillConfig.enabledSelected(skills).toArray(String[]::new));
        }
    }

    /** 将冻结的 MCP 声明转换为工具配置。 */
    private ToolsConfig toolsConfig(
            List<DurableAgentDefinition.DurableMcpServer> servers) {
        if (servers == null || servers.isEmpty()) return null;
        Map<String, McpServerConfig> values = new LinkedHashMap<>();
        for (DurableAgentDefinition.DurableMcpServer server : servers) {
            McpServerConfig config = new McpServerConfig();
            config.setTransport(server.transport());
            if (server.command() != null) config.setCommand(server.command());
            if (!server.args().isEmpty()) config.setArgs(server.args());
            if (server.url() != null) config.setUrl(server.url());
            if (!server.headers().isEmpty()) config.setHeaders(server.headers());
            if (!server.enableTools().isEmpty()) config.setEnableTools(server.enableTools());
            values.put(server.name(), config);
        }
        ToolsConfig tools = new ToolsConfig();
        tools.setMcpServers(values);
        return tools;
    }

    /** 构造子智能体的 Harness 配置。 */
    private HarnessConfig configForSubagent(
            DurableAgentDefinition.DurableSubagentDefinition child) {
        ModelConfig model = globalModel.model();
        return new HarnessConfig(
                child.name(),
                child.sysPrompt(),
                HarnessMode.STANDARD,
                model,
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

}

