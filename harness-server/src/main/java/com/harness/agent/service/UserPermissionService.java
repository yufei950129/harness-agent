package com.harness.agent.service;

import com.harness.agent.entity.SysMenuEntity;
import com.harness.agent.repository.SysMenuRepository;
import com.harness.agent.entity.SysRoleEntity;
import com.harness.agent.entity.SysRoleMenuEntity;
import com.harness.agent.repository.SysRoleMenuRepository;
import com.harness.agent.repository.SysRoleRepository;
import com.harness.agent.entity.SysUserRoleEntity;
import com.harness.agent.repository.SysUserRoleRepository;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.util.PatternMatchUtils;
import org.springframework.util.StringUtils;
import com.harness.agent.auth.LoginUser;
import com.harness.agent.entity.UserEntity;

/** 根据用户角色和角色菜单计算登录权限集合。 */
@Service
public class UserPermissionService {

    /** 超级管理员通配权限。 */
    public static final String ALL_PERMISSION = "*:*:*";
    /** 超级管理员角色标识。 */
    public static final String SUPER_ADMIN = "admin";

    /** 用户角色关联仓库。 */
    private final SysUserRoleRepository userRoles;
    /** 角色仓库。 */
    private final SysRoleRepository roles;
    /** 角色菜单关联仓库。 */
    private final SysRoleMenuRepository roleMenus;
    /** 菜单仓库。 */
    private final SysMenuRepository menus;

    /** 注入若依权限体系相关仓库。 */
    public UserPermissionService(
            SysUserRoleRepository userRoles,
            SysRoleRepository roles,
            SysRoleMenuRepository roleMenus,
            SysMenuRepository menus) {
        this.userRoles = userRoles;
        this.roles = roles;
        this.roleMenus = roleMenus;
        this.menus = menus;
    }

    /** 返回用户有效角色的角色标识集合。 */
    public Set<String> rolePermissions(UserEntity user) {
        Set<String> result = new LinkedHashSet<>();
        for (SysRoleEntity role : activeRoles(user.getId())) {
            result.add(role.getRoleKey());
        }
        return result;
    }

    /** 计算用户菜单权限集合，超级管理员返回通配权限。 */
    public Set<String> menuPermissions(UserEntity user) {
        List<SysRoleEntity> active = activeRoles(user.getId());
        if (active.stream().anyMatch(role -> SUPER_ADMIN.equals(role.getRoleKey()))) {
            return Set.of(ALL_PERMISSION);
        }
        if (active.isEmpty()) {
            return Set.of();
        }
        Set<Long> roleIds =
                active.stream().map(SysRoleEntity::getId).collect(java.util.stream.Collectors.toSet());
        Set<Long> menuIds =
                roleMenus.findByRoleIdIn(roleIds).stream()
                        .map(SysRoleMenuEntity::getMenuId)
                        .collect(java.util.stream.Collectors.toSet());
        if (menuIds.isEmpty()) {
            return Set.of();
        }
        Set<String> result = new LinkedHashSet<>();
        for (SysMenuEntity menu : menus.findAllById(menuIds)) {
            if (!"0".equals(menu.getStatus())) {
                continue;
            }
            if (StringUtils.hasText(menu.getPerms())) {
                result.add(menu.getPerms().trim());
            }
        }
        return result;
    }

    /** 判断当前登录用户是否拥有指定权限。 */
    public boolean hasPermission(String permission) {
        LoginUser user = currentLoginUser();
        return hasPermission(user == null ? Set.of() : user.getPermissions(), permission);
    }

    /** 判断权限集合是否包含指定权限，支持通配符匹配。 */
    public static boolean hasPermission(Collection<String> permissions, String permission) {
        return permissions != null
                && permissions.stream()
                        .filter(StringUtils::hasText)
                        .anyMatch(
                                value ->
                                        ALL_PERMISSION.equals(value)
                                                || PatternMatchUtils.simpleMatch(
                                                        value, permission));
    }

    /** 查询用户处于启用状态的角色。 */
    private List<SysRoleEntity> activeRoles(Long userId) {
        Set<Long> roleIds =
                userRoles.findByUserId(userId).stream()
                        .map(SysUserRoleEntity::getRoleId)
                        .collect(java.util.stream.Collectors.toSet());
        if (roleIds.isEmpty()) {
            return List.of();
        }
        return roles.findAllById(roleIds).stream()
                .filter(role -> "0".equals(role.getStatus()))
                .toList();
    }

    /** 获取当前安全上下文中的登录用户。 */
    private LoginUser currentLoginUser() {
        var authentication =
                org.springframework.security.core.context.SecurityContextHolder.getContext()
                        .getAuthentication();
        if (authentication == null
                || !(authentication.getPrincipal() instanceof LoginUser loginUser)) {
            return null;
        }
        return loginUser;
    }
}

