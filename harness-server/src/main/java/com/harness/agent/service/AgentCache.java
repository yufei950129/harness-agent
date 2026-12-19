package com.harness.agent.service;

import com.harness.agent.mcp.McpConfigChangedEvent;
import com.harness.agent.kernel.AgentFactory;
import com.harness.agent.kernel.HarnessConfig;
import com.harness.agent.skill.SkillConfigChangedEvent;
import com.harness.agent.spi.ModelConfig;
import com.harness.agent.spi.WorkspacePermission;
import io.agentscope.harness.agent.HarnessAgent;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.context.event.EventListener;

/**
 * Agent 缓存。
 *
 * <p>按“模型配置 + 工作区 + 权限 + 计划模式 + 目标”缓存 {@link HarnessAgent}。</p>
 */
public class AgentCache {

    /** Agent 组装工厂。 */
    private final AgentFactory factory;
    /** 基础 Harness 配置。 */
    private final HarnessConfig baseConfig;
    /** 按配置键缓存的 Agent 实例表。 */
    private final ConcurrentMap<String, HarnessAgent> cache = new ConcurrentHashMap<>();

    /** 注入 Agent 工厂与基础配置。 */
    public AgentCache(AgentFactory factory, HarnessConfig baseConfig) {
        this.factory = factory;
        this.baseConfig = baseConfig;
    }

    /** 获取或创建指定配置的 Agent。 */
    public HarnessAgent get(
            ModelConfig model,
            String compactionModel,
            String workspaceDir,
            WorkspacePermission permission,
            boolean planMode,
            String goal,
            String sysPrompt) {
        return cache.computeIfAbsent(
                key(model, workspaceDir, permission, planMode, goal, sysPrompt),
                k ->
                        factory.create(
                                baseConfig
                                        .withModel(model)
                                        .withCompactionModel(compactionModel)
                                        .withSysPrompt(sysPrompt)
                                        .withWorkspace(workspaceDir)
                                        .withPermission(permission)
                                        .withPlanMode(planMode)
                                        .withGoal(goal)));
    }

    /** 构建用于切换计划状态的轻量 Agent。 */
    public HarnessAgent planStateAgent(
            ModelConfig model,
            String compactionModel,
            String workspaceDir,
            WorkspacePermission permission,
            boolean planMode,
            String goal,
            String sysPrompt) {
        return factory.createPlanStateAgent(
                baseConfig
                        .withModel(model)
                        .withCompactionModel(compactionModel)
                        .withSysPrompt(sysPrompt)
                        .withWorkspace(workspaceDir)
                        .withPermission(permission)
                        .withPlanMode(planMode)
                        .withGoal(goal));
    }

    /** 清空全部缓存的 Agent。 */
    public void evictAll() {
        cache.clear();
    }

    /** MCP 服务启停后，下一次对话必须按最新配置重建工具集。 */
    @EventListener
    public void onMcpConfigChanged(McpConfigChangedEvent event) {
        evictAll();
    }

    /** 技能集合或启用状态变化后，下一次对话按最新技能重建 Agent。 */
    @EventListener
    public void onSkillConfigChanged(SkillConfigChangedEvent event) {
        evictAll();
    }

    /** 运维修改统一模型后清空全部缓存，下一次对话立即使用新配置。 */
    @EventListener
    public void onGlobalModelConfigChanged(GlobalModelConfigChangedEvent event) {
        evictAll();
    }

    /** 生成缓存键。 */
    private String key(
            ModelConfig model,
            String workspaceDir,
            WorkspacePermission permission,
            boolean planMode,
            String goal,
            String sysPrompt) {
        return String.join(
                "|",
                model.provider(),
                model.modelName(),
                model.apiKey(),
                model.baseUrl(),
                String.valueOf(model.stream()),
                workspaceDir == null ? "" : workspaceDir,
                permission == null ? "" : permission.mode(),
                String.valueOf(planMode),
                goal == null ? "" : goal,
                sysPrompt == null ? "" : String.valueOf(sysPrompt.hashCode()));
    }
}
