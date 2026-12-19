package com.harness.agent.kernel;

import com.harness.agent.spi.HarnessMode;
import com.harness.agent.spi.ModelConfig;
import com.harness.agent.spi.ModelProvider;
import com.harness.agent.spi.PermissionPolicyProvider;
import com.harness.agent.spi.ToolProvider;
import com.harness.agent.spi.WorkspacePermission;
import io.agentscope.core.skill.SkillFilter;
import io.agentscope.core.skill.repository.AgentSkillRepository;
import io.agentscope.harness.agent.tools.ToolsConfig;
import io.agentscope.core.middleware.MiddlewareBase;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.ToolSchema;
import io.agentscope.core.permission.PermissionContextState;
import io.agentscope.core.state.AgentStateStore;
import io.agentscope.core.state.JsonFileAgentStateStore;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.harness.agent.DistributedStore;
import io.agentscope.harness.agent.filesystem.remote.RemoteFilesystem;
import io.agentscope.harness.agent.filesystem.remote.store.BaseStore;
import io.agentscope.harness.agent.filesystem.spec.RemoteFilesystemSpec;
import io.agentscope.harness.agent.filesystem.spec.SandboxFilesystemSpec;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.harness.agent.memory.compaction.CompactionConfig;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;

/**
 * Agent 装配工厂。
 *
 * <p>根据 {@link HarnessConfig} 和发现的插件，组装出完整的 {@link HarnessAgent}。</p>
 */
public class AgentFactory {

    /** 模型提供方列表。 */
    private final List<ModelProvider> modelProviders;
    /** 工具提供方列表。 */
    private final List<ToolProvider> toolProviders;
    /** 权限策略提供方列表。 */
    private final List<PermissionPolicyProvider> permissionProviders;
    /** 已注册的中间件列表。 */
    private final List<MiddlewareBase> middlewares;
    /** 技能仓库配置提供方。 */
    private final SkillConfigProvider skillConfigProvider;
    /** MCP 工具配置提供方。 */
    private final McpConfigProvider mcpConfigProvider;
    /** 沙箱文件系统配置提供方。 */
    private final SandboxSpecProvider sandboxSpecProvider;
    /** 显式 Agent 状态存储；本地模式为 JSON 文件，分布式模式可为空。 */
    private final AgentStateStore stateStore;
    /** JDBC/数据库分布式存储。 */
    private final DistributedStore distributedStore;

    /** 注入模型、工具、权限、中间件与技能配置提供方。 */
    public AgentFactory(
            List<ModelProvider> modelProviders,
            List<ToolProvider> toolProviders,
            List<PermissionPolicyProvider> permissionProviders,
            List<MiddlewareBase> middlewares,
            SkillConfigProvider skillConfigProvider,
            McpConfigProvider mcpConfigProvider,
            SandboxSpecProvider sandboxSpecProvider,
            AgentStateStore stateStore,
            DistributedStore distributedStore) {
        this.modelProviders = modelProviders;
        this.toolProviders = toolProviders;
        this.permissionProviders = permissionProviders;
        this.middlewares = middlewares;
        this.skillConfigProvider = skillConfigProvider;
        this.mcpConfigProvider = mcpConfigProvider;
        this.sandboxSpecProvider = sandboxSpecProvider;
        this.stateStore = stateStore;
        this.distributedStore = distributedStore;
    }

    /**
     * 创建完整 Agent。
     *
     * <p>依次配置模型、工具集、工作区、状态存储、压缩策略、权限、计划模式、技能、MCP、沙箱和中间件。</p>
     */
    public HarnessAgent create(HarnessConfig config) {
        Model model = resolveModel(config.model());
        Toolkit toolkit = createToolkit(config.mode());
        HarnessAgent.Builder builder = baseBuilder(config, model, toolkit);
        configureStorage(builder, config);
        applyRuntimeConfiguration(builder, config);
        return builder.build();
    }

    /**
     * 创建由 Durable 运行时独占管理的 Agent Builder。
     *
     * <p>Durable 的 Journal 审计边界覆盖整个 Agent 执行，因此不能复用普通会话的 Agent 缓存，
     * 也不能挂载 {@code stateStore} 或 {@code distributedStore}，否则同一轮执行会出现两套
     * 持久化所有权。沙箱文件系统仍然保留，以支持 shell、Python 和产物生成等能力。</p>
     */
    public HarnessAgent.Builder createDurableBuilder(HarnessConfig config) {
        return createDurableBuilder(config, null);
    }

    /**
     * 创建绑定 Durable Session 工作区的 Agent Builder。
     *
     * <p>Durable workspace 通过 {@code workspace} 前缀挂载为附加文件系统，而不是替换主
     * 文件系统。这样配置了沙箱时 shell、Python 和产物工具仍由沙箱提供；未配置沙箱时，
     * 文件读写仍然完全落在 Durable Session 的恢复快照中。</p>
     *
     * @param workspace Durable Session 私有的底层存储，可为 null
     */
    public HarnessAgent.Builder createDurableBuilder(
            HarnessConfig config, BaseStore workspace) {
        return createDurableBuilder(config, workspace, true);
    }

    /**
     * 创建 Durable Agent Builder，并显式选择技能应用范围。
     *
     * @param useDefaultSkillScope true 仅加载普通对话默认技能；false 供显式选择技能的自定义智能体使用
     */
    public HarnessAgent.Builder createDurableBuilder(
            HarnessConfig config, BaseStore workspace, boolean useDefaultSkillScope) {
        return createDurableBuilder(config, workspace, useDefaultSkillScope, null);
    }

    /**
     * 创建使用外部已初始化工具的 Durable Agent Builder。
     *
     * <p>Durable 模式按轮重建 Agent，但 MCP 连接可以由应用级共享注册表长期持有。
     * 这里把共享工具引用注册到本轮的 Toolkit 副本中；Toolkit 的构建副本不拥有源
     * MCP 客户端，因此本轮结束不会关闭共享连接。传入非 {@code null} 的共享工具列表
     *（空列表也算）时，不再附加普通会话的全局 MCP 配置，避免重复注册。</p>
     */
    public HarnessAgent.Builder createDurableBuilder(
            HarnessConfig config,
            BaseStore workspace,
            boolean useDefaultSkillScope,
            List<AgentTool> sharedMcpTools) {
        Model model = resolveModel(config.model());
        Toolkit toolkit = createToolkit(config.mode());
        if (sharedMcpTools != null) {
            for (AgentTool tool : sharedMcpTools) {
                toolkit.registerAgentTool(tool);
            }
        }
        HarnessAgent.Builder builder = baseBuilder(config, model, toolkit);
        // 人工执行请求作为 schema-only 外部工具交给 Durable 宿主暂停并等待结果。
        builder.registerExternalSchemas(durableExternalSchemas());
        SkillFilter filter =
                skillConfigProvider == null
                        ? null
                        : useDefaultSkillScope
                                ? skillConfigProvider.defaultFilter()
                                : skillConfigProvider.filter();
        applyRuntimeConfiguration(builder, config, filter, sharedMcpTools == null);

        SandboxFilesystemSpec sandbox = sandboxSpec();
        if (sandbox != null) {
            builder.filesystem(sandbox);
        }
        if (workspace != null) {
            builder.filesystemRoute(
                    "workspace",
                    new RemoteFilesystem(workspace, List.of("workspace")));
        }
        return builder;
    }

    /** Durable 模式下的人工介入外部工具声明。 */
    private static List<ToolSchema> durableExternalSchemas() {
        ToolSchema humanAction =
                ToolSchema.builder()
                        .name("request_human_action")
                        .description(
                                "当任务必须由真实人员在外部业务系统完成后调用。"
                                        + "调用后当前 Turn 会暂停并等待人工提交结果。"
                                        + "不要用它替代可以在本地执行的文件、终端或网络操作。")
                        .parameters(
                                Map.of(
                                        "type",
                                        "object",
                                        "properties",
                                        Map.of(
                                                "title",
                                                Map.of(
                                                        "type",
                                                        "string",
                                                        "description",
                                                        "需要人工完成的事项标题"),
                                                "instructions",
                                                Map.of(
                                                        "type",
                                                        "string",
                                                        "description",
                                                        "交给人工执行的详细步骤和验收要求")),
                                        "required",
                                        List.of("title", "instructions"),
                                        "additionalProperties",
                                        false))
                        .build();
        return List.of(humanAction);
    }

    /** 组装普通会话与 Durable 会话共享的基础 Agent 配置。 */
    private HarnessAgent.Builder baseBuilder(
            HarnessConfig config, Model model, Toolkit toolkit) {
        return HarnessAgent.builder()
                // 普通 Agent 继续使用 stateStore/distributedStore；Journal 只由
                // Durable Adapter 在执行时显式开启，避免沙箱文件系统不支持 Journal。
                .journalEnabled(false)
                .name(config.name())
                .sysPrompt(effectiveSysPrompt(config))
                .model(model)
                .toolkit(toolkit)
                .workspace(Paths.get(config.workspaceDir()))
                .compaction(buildCompactionConfig(config))
                .maxIters(config.maxIters());
    }

    /** 应用权限、计划模式、技能、MCP 与中间件。 */
    private void applyRuntimeConfiguration(
            HarnessAgent.Builder builder, HarnessConfig config) {
        SkillFilter filter =
                skillConfigProvider == null ? null : skillConfigProvider.defaultFilter();
        applyRuntimeConfiguration(builder, config, filter);
    }

    /** 应用权限、计划模式与技能过滤等运行时配置。 */
    private void applyRuntimeConfiguration(
            HarnessAgent.Builder builder, HarnessConfig config, SkillFilter skillFilter) {
        applyRuntimeConfiguration(builder, config, skillFilter, true);
    }

    /** 应用运行时配置，并可选是否附加普通会话的全局 MCP 配置。 */
    private void applyRuntimeConfiguration(
            HarnessAgent.Builder builder,
            HarnessConfig config,
            SkillFilter skillFilter,
            boolean applyDefaultMcp) {
        PermissionContextState permission = resolvePermission(config.permission());
        if (permission != null) {
            builder.permissionContext(permission);
        }
        if (config.planMode()) {
            builder.enablePlanMode();
        }
        if (skillConfigProvider != null) {
            List<AgentSkillRepository> repos = skillConfigProvider.repositories();
            if (repos != null && !repos.isEmpty()) {
                builder.skillRepositories(repos);
            }
            if (skillFilter != null) {
                builder.skillFilter(skillFilter);
            }
        }
        if (applyDefaultMcp && mcpConfigProvider != null) {
            ToolsConfig toolsConfig = mcpConfigProvider.toolsConfig();
            if (toolsConfig != null) {
                builder.toolsConfig(toolsConfig);
            }
        }
        for (MiddlewareBase middleware : middlewares) {
            builder.middleware(middleware);
        }
    }

    /**
     * 创建用于切换计划模式的轻量 Agent。
     *
     * <p>该 Agent 只读写持久化的计划状态，不初始化 MCP 等重资源，避免不可达服务阻塞请求。</p>
     */
    public HarnessAgent createPlanStateAgent(HarnessConfig config) {
        Model model = resolveModel(config.model());
        HarnessAgent.Builder builder =
                HarnessAgent.builder()
                        .journalEnabled(false)
                        .name(config.name())
                        .sysPrompt(effectiveSysPrompt(config))
                        .model(model)
                        .toolkit(new Toolkit())
                        .workspace(Paths.get(config.workspaceDir()))
                        .maxIters(1)
                        .enablePlanMode()
                        .disableToolsConfig()
                        .disableSubagents()
                        .disableMemoryTools()
                        .disableMemoryHooks()
                        .disableTranscript()
                        .disableWorkspaceContext()
                        .disableDynamicSkills()
                        .disableDefaultWorkspaceSkills()
                        .disableDynamicSubagents();
        // 计划状态 Agent 只读写持久化计划，不需要 shell，跳过沙箱避免额外拉起容器。
        configureStorage(builder, config, false);
        PermissionContextState permission = resolvePermission(config.permission());
        if (permission != null) {
            builder.permissionContext(permission);
        }
        return builder.build();
    }

    /**
     * 为 Builder 配置状态存储与文件系统。
     *
     * <p>状态存储优先级为显式 AgentStateStore、JDBC 分布式存储、本地 JSON 文件。
     * 文件系统优先级为沙箱、远程（分布式）、本地默认：只要配置了 Docker 沙箱就一律启用，
     * 因为沙箱是 shell 工具与 python-pptx 等运行环境的唯一来源；没有沙箱时分布式模式
     * 才回退到远程文件系统。</p>
     */
    public void configureStorage(HarnessAgent.Builder builder, HarnessConfig config) {
        configureStorage(builder, config, true);
    }

    /**
     * 为 Builder 配置状态存储与文件系统。
     *
     * @param allowSandbox 是否允许应用沙箱文件系统；不需要执行代码的轻量 Agent 传 false
     */
    public void configureStorage(
            HarnessAgent.Builder builder, HarnessConfig config, boolean allowSandbox) {
        if (stateStore != null) {
            builder.stateStore(stateStore);
        } else if (distributedStore != null) {
            builder.distributedStore(distributedStore);
        } else {
            builder.stateStore(new JsonFileAgentStateStore(Paths.get(config.stateDir())));
        }
        configureFilesystem(builder, allowSandbox);
    }

    /**
     * 配置文件系统。
     *
     * <p>沙箱优先：分布式模式也照常应用沙箱，避免退化成只有文件读写的远程文件系统
     * （那样 Agent 拿不到 shell 工具，无法执行脚本生成 pptx / docx 等产物）。
     * 未配置沙箱时，分布式模式回退到远程文件系统。</p>
     */
    private void configureFilesystem(HarnessAgent.Builder builder, boolean allowSandbox) {
        SandboxFilesystemSpec sandboxSpec = allowSandbox ? sandboxSpec() : null;
        if (sandboxSpec != null) {
            builder.filesystem(sandboxSpec);
            return;
        }
        if (distributedStore != null) {
            builder.filesystem(new RemoteFilesystemSpec().sharedLocalWorkspace(true));
        }
    }

    /** 根据是否配置目标，拼接最终系统提示词。 */
    private String effectiveSysPrompt(HarnessConfig config) {
        String base = SvgDiagramPrompt.apply(config.sysPrompt());
        String goal = config.goal();
        if (goal == null || goal.isBlank()) {
            return base;
        }
        return base + "\n\n【当前目标】" + goal + "\n在执行过程中请始终围绕该目标推进。";
    }

    /** 根据名称查找模型提供方并创建模型。 */
    public Model resolveModel(ModelConfig config) {
        for (ModelProvider provider : modelProviders) {
            if (provider.name().equalsIgnoreCase(config.provider())) {
                return provider.createModel(config);
            }
        }
        throw new IllegalStateException("No ModelProvider registered for: " + config.provider());
    }

    /**
     * 组装上下文压缩配置。
     *
     * <p>触发是双维度的：消息条数达到 {@code compactionTrigger}，或 token 数超过
     * 「模型上下文窗口 - reserved」。{@code reserved} 是留给输出与系统提示的余量，
     * 不显式收缩的话（框架默认 20K）会在很大的上下文里过早触发。</p>
     *
     * <p>压缩摘要本身也是一次模型调用。配置了 {@code compactionModel} 时，
     * 沿用主模型的 provider / 密钥，只替换模型名，用更便宜的模型做摘要。</p>
     */
    private CompactionConfig buildCompactionConfig(HarnessConfig config) {
        return compactionConfig(
                config.compactionTrigger(),
                config.compactionKeep(),
                config.compactionReserved(),
                config.compactionModel(),
                config.model());
    }

    /**
     * 组装上下文压缩配置（供自定义智能体等直接复用）。
     *
     * @param trigger 消息条数触发阈值
     * @param keep 压缩后保留的消息条数
     * @param reserved 预留的上下文余量（token）
     * @param summaryModel 摘要模型名，为空则用 {@code baseModel}
     * @param baseModel 主模型配置，用于复用 provider / 密钥
     */
    public CompactionConfig compactionConfig(
            int trigger, int keep, int reserved, String summaryModel, ModelConfig baseModel) {
        CompactionConfig.Builder builder =
                CompactionConfig.builder()
                        .triggerMessages(trigger)
                        .keepMessages(keep)
                        .reserved(reserved);

        if (summaryModel != null
                && !summaryModel.isBlank()
                && baseModel != null
                && !summaryModel.equalsIgnoreCase(baseModel.modelName())) {
            ModelConfig summaryConfig =
                    ModelConfig.of(
                            baseModel.provider(),
                            summaryModel,
                            baseModel.apiKey(),
                            baseModel.baseUrl(),
                            false);
            builder.model(resolveModel(summaryConfig));
        }
        return builder.build();
    }

    /** 根据运行模式创建并填充工具集。 */
    public Toolkit createToolkit(HarnessMode mode) {
        Toolkit toolkit = new Toolkit();
        for (ToolProvider provider : toolProviders) {
            if (mode == HarnessMode.STANDARD) {
                provider.register(toolkit);
            }
        }
        return toolkit;
    }

    /** 将工作区权限转换为 AgentScope 权限上下文。 */
    public PermissionContextState resolvePermission(WorkspacePermission permission) {
        return permissionProviders.isEmpty()
                ? null
                : permissionProviders.get(0).createPermissionContext(permission);
    }

    /** 返回已注册的中间件列表。 */
    public List<MiddlewareBase> getMiddlewares() {
        return middlewares;
    }

    /** 返回新的沙箱配置；未启用沙箱时返回 null。 */
    public SandboxFilesystemSpec sandboxSpec() {
        return sandboxSpecProvider == null ? null : sandboxSpecProvider.spec();
    }
}
