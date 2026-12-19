package com.harness.agent.kernel;

import com.harness.agent.spi.HarnessMode;
import com.harness.agent.spi.ModelConfig;
import com.harness.agent.spi.WorkspacePermission;

/**
 * 组装 Agent 所需的完整配置。
 *
 * <p>包含名称、系统提示词、模式、模型、工作区、状态目录、最大轮数、压缩参数、权限、计划模式和目标。</p>
 */
public record HarnessConfig(
        String name,
        String sysPrompt,
        HarnessMode mode,
        ModelConfig model,
        String workspaceDir,
        String stateDir,
        int maxIters,
        int compactionTrigger,
        int compactionKeep,
        int compactionReserved,
        String compactionModel,
        WorkspacePermission permission,
        boolean planMode,
        String goal) {

    /** 默认预留的上下文余量（留给输出与系统提示）。 */
    public static final int DEFAULT_COMPACTION_RESERVED = 8_000;

    /** 返回默认配置，便于测试和快速启动。 */
    public static HarnessConfig defaults() {
        return new HarnessConfig(
                "assistant",
                "You are a helpful assistant.",
                HarnessMode.STANDARD,
                ModelConfig.of("deepseek", "deepseek-v4-pro", "", "https://api.deepseek.com/v1", true),
                ".agentscope/workspace",
                System.getProperty("user.home") + "/.agentscope/sessions",
                30,
                30,
                10,
                DEFAULT_COMPACTION_RESERVED,
                null,
                WorkspacePermission.FULL,
                false,
                null);
    }

    /** 替换模型配置。 */
    public HarnessConfig withModel(ModelConfig newModel) {
        return new HarnessConfig(
                name, sysPrompt, mode, newModel, workspaceDir, stateDir, maxIters,
                compactionTrigger, compactionKeep, compactionReserved, compactionModel,
                permission, planMode, goal);
    }

    /** 替换上下文压缩模型。 */
    public HarnessConfig withCompactionModel(String newCompactionModel) {
        return new HarnessConfig(
                name, sysPrompt, mode, model, workspaceDir, stateDir, maxIters,
                compactionTrigger, compactionKeep, compactionReserved, newCompactionModel,
                permission, planMode, goal);
    }

    /** 替换系统提示词。 */
    public HarnessConfig withSysPrompt(String newSysPrompt) {
        return new HarnessConfig(
                name, newSysPrompt, mode, model, workspaceDir, stateDir, maxIters,
                compactionTrigger, compactionKeep, compactionReserved, compactionModel,
                permission, planMode, goal);
    }

    /** 替换工作区目录。 */
    public HarnessConfig withWorkspace(String newWorkspaceDir) {
        return new HarnessConfig(
                name, sysPrompt, mode, model, newWorkspaceDir, stateDir, maxIters,
                compactionTrigger, compactionKeep, compactionReserved, compactionModel,
                permission, planMode, goal);
    }

    /** 替换工作区权限。 */
    public HarnessConfig withPermission(WorkspacePermission newPermission) {
        return new HarnessConfig(
                name, sysPrompt, mode, model, workspaceDir, stateDir, maxIters,
                compactionTrigger, compactionKeep, compactionReserved, compactionModel,
                newPermission, planMode, goal);
    }

    /** 设置计划模式开关。 */
    public HarnessConfig withPlanMode(boolean newPlanMode) {
        return new HarnessConfig(
                name, sysPrompt, mode, model, workspaceDir, stateDir, maxIters,
                compactionTrigger, compactionKeep, compactionReserved, compactionModel,
                permission, newPlanMode, goal);
    }

    /** 设置会话目标。 */
    public HarnessConfig withGoal(String newGoal) {
        return new HarnessConfig(
                name, sysPrompt, mode, model, workspaceDir, stateDir, maxIters,
                compactionTrigger, compactionKeep, compactionReserved, compactionModel,
                permission, planMode, newGoal);
    }
}
