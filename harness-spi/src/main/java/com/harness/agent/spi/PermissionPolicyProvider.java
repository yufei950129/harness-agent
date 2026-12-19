package com.harness.agent.spi;

import io.agentscope.core.permission.PermissionContextState;

/**
 * 权限策略提供方。
 *
 * <p>把工作区权限级别转换成 AgentScope 的权限上下文，控制允许 / 询问 / 拒绝行为。</p>
 */
public interface PermissionPolicyProvider extends Plugin {

    /** 根据工作区权限创建权限上下文。 */
    PermissionContextState createPermissionContext(WorkspacePermission permission);
}
