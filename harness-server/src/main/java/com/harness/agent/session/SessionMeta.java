package com.harness.agent.session;

/** 会话最小元数据：工作区、权限、计划模式、目标和绑定智能体。 */
public record SessionMeta(
        String sessionId,
        String workspace,
        String workspaceName,
        String permission,
        boolean planMode,
        String goal,
        Long agentId,
        String durableThreadId,
        String durableTurnId) {}
