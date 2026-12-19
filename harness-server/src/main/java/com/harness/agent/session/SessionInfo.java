package com.harness.agent.session;

/** 会话摘要，附带工作区和权限信息。 */
public record SessionInfo(
        String sessionId,
        String title,
        long updatedAt,
        int messageCount,
        String workspace,
        String workspaceName,
        String permission,
        boolean pinned,
        boolean archived) {}
