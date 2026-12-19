package com.harness.agent.service;

import java.util.Set;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import com.harness.agent.auth.LoginUser;
import com.harness.agent.entity.UserEntity;
import com.harness.agent.repository.UserRepository;

/** 加载用户、有效角色和菜单权限，构造 Redis 登录主体。 */
@Service
public class HarnessUserDetailsService implements UserDetailsService {

    /** 用户数据仓库。 */
    private final UserRepository users;
    /** 权限计算服务。 */
    private final UserPermissionService permissions;

    /** 注入用户仓库与权限服务。 */
    public HarnessUserDetailsService(
            UserRepository users, UserPermissionService permissions) {
        this.users = users;
        this.permissions = permissions;
    }

    /** 按用户名加载用户，校验启用状态并构造登录主体。 */
    @Override
    public UserDetails loadUserByUsername(String username)
            throws UsernameNotFoundException {
        UserEntity user =
                users.findByUsername(username)
                        .orElseThrow(
                                () ->
                                        new UsernameNotFoundException(
                                                "用户名或密码错误"));
        if (!"0".equals(user.getStatus())) {
            throw new DisabledException("账号已停用");
        }
        return createLoginUser(user);
    }

    /** 组装 Redis 登录主体及其角色、菜单权限集合。 */
    public LoginUser createLoginUser(UserEntity user) {
        Set<String> roles = permissions.rolePermissions(user);
        Set<String> menuPermissions = permissions.menuPermissions(user);
        return new LoginUser(user, roles, menuPermissions);
    }
}

