package com.harness.agent.plugin;

import com.harness.agent.spi.PermissionPolicyProvider;
import com.harness.agent.spi.WorkspacePermission;
import io.agentscope.core.permission.PermissionBehavior;
import io.agentscope.core.permission.PermissionContextState;
import io.agentscope.core.permission.PermissionMode;
import io.agentscope.core.permission.PermissionRule;
import org.springframework.stereotype.Component;

/** 默认权限策略：放行只读工具，其余交给框架默认规则。 */
@Component
public class DefaultPermissionPolicyProvider implements PermissionPolicyProvider {

    /** 插件名称。 */
    @Override
    public String name() {
        return "default-permission";
    }

    /** 创建工作区权限上下文，并放行只读工具。 */
    @Override
    public PermissionContextState createPermissionContext(WorkspacePermission permission) {
        return PermissionContextState.builder()
                .mode(PermissionMode.valueOf(permission.mode()))
                .addAllowRule(
                        "get_current_time",
                        new PermissionRule("get_current_time", null, PermissionBehavior.ALLOW, "policy"))
                .addAllowRule(
                        "get_archive_num",
                        new PermissionRule("get_archive_num", null, PermissionBehavior.ALLOW, "policy"))
                .build();
    }
}
