package com.harness.agent.auth;

import org.springframework.stereotype.Component;
import com.harness.agent.service.UserPermissionService;

/** 供 {@code @PreAuthorize("@ss.hasPermi(...)")} 使用的权限判断。 */
@Component("ss")
public class PermissionGuard {

    /** 用户权限查询服务。 */
    private final UserPermissionService permissions;

    /** 注入权限查询服务。 */
    public PermissionGuard(UserPermissionService permissions) {
        this.permissions = permissions;
    }

    /** 判断当前登录用户是否拥有指定权限。 */
    public boolean hasPermi(String permission) {
        return permissions.hasPermission(permission);
    }
}

