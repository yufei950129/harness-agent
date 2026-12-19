package com.harness.agent.auth;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import com.harness.agent.entity.UserEntity;

/** Redis 中保存的登录用户身份与权限集合。 */
public class LoginUser implements UserDetails, Serializable {

    @Serial private static final long serialVersionUID = 1L;

    /** 用户 ID。 */
    private Long userId;
    /** 部门 ID。 */
    private Long deptId;
    /** 用户名。 */
    private String username;
    /** 昵称。 */
    private String nickname;
    /** 密码哈希，仅认证时使用，不序列化。 */
    private String passwordHash;
    /** Redis 登录会话 ID。 */
    private String sessionId;
    /** 最近一次登录或续期时间（毫秒）。 */
    private long loginTime;
    /** 会话过期时间（毫秒）。 */
    private long expireTime;
    /** 角色标识集合。 */
    private Set<String> roles = new LinkedHashSet<>();
    /** 菜单权限标识集合。 */
    private Set<String> permissions = new LinkedHashSet<>();

    /** 反序列化用无参构造。 */
    public LoginUser() {}

    /** 由用户实体与权限集合构造登录主体。 */
    public LoginUser(UserEntity user, Set<String> roles, Set<String> permissions) {
        this.userId = user.getId();
        this.deptId = user.getDeptId();
        this.username = user.getUsername();
        this.nickname = user.getNickname();
        this.passwordHash = user.getPasswordHash();
        this.roles = new LinkedHashSet<>(roles == null ? Set.of() : roles);
        this.permissions =
                new LinkedHashSet<>(permissions == null ? Set.of() : permissions);
    }

    /** 返回用户 ID。 */
    public Long getUserId() {
        return userId;
    }

    /** 设置用户 ID。 */
    public void setUserId(Long userId) {
        this.userId = userId;
    }

    /** 返回部门 ID。 */
    public Long getDeptId() {
        return deptId;
    }

    /** 设置部门 ID。 */
    public void setDeptId(Long deptId) {
        this.deptId = deptId;
    }

    /** 返回用户名。 */
    @Override
    public String getUsername() {
        return username;
    }

    /** 设置用户名。 */
    public void setUsername(String username) {
        this.username = username;
    }

    /** 返回昵称。 */
    public String getNickname() {
        return nickname;
    }

    /** 设置昵称。 */
    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    /** 返回密码哈希，不参与 JSON 序列化。 */
    @JsonIgnore
    @Override
    public String getPassword() {
        return passwordHash;
    }

    /** 设置密码哈希。 */
    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    /** 返回 Redis 会话 ID。 */
    public String getSessionId() {
        return sessionId;
    }

    /** 设置 Redis 会话 ID。 */
    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    /** 返回最近登录或续期时间。 */
    public long getLoginTime() {
        return loginTime;
    }

    /** 设置最近登录或续期时间。 */
    public void setLoginTime(long loginTime) {
        this.loginTime = loginTime;
    }

    /** 返回会话过期时间。 */
    public long getExpireTime() {
        return expireTime;
    }

    /** 设置会话过期时间。 */
    public void setExpireTime(long expireTime) {
        this.expireTime = expireTime;
    }

    /** 返回角色标识集合。 */
    public Set<String> getRoles() {
        return roles;
    }

    /** 设置角色标识集合。 */
    public void setRoles(Set<String> roles) {
        this.roles = roles == null ? new LinkedHashSet<>() : new LinkedHashSet<>(roles);
    }

    /** 返回菜单权限标识集合。 */
    public Set<String> getPermissions() {
        return permissions;
    }

    /** 设置菜单权限标识集合。 */
    public void setPermissions(Set<String> permissions) {
        this.permissions =
                permissions == null ? new LinkedHashSet<>() : new LinkedHashSet<>(permissions);
    }

    /** 将权限与角色转换为 Spring Security 授权集合。 */
    @JsonIgnore
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        Set<String> authorities = new LinkedHashSet<>();
        permissions.stream()
                .filter(Objects::nonNull)
                .filter(value -> !value.isBlank())
                .forEach(authorities::add);
        roles.stream()
                .filter(Objects::nonNull)
                .filter(value -> !value.isBlank())
                .map(value -> value.startsWith("ROLE_") ? value : "ROLE_" + value)
                .forEach(authorities::add);
        return authorities.stream()
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
    }

    /** 账号不设过期时间。 */
    @JsonIgnore
    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    /** 账号不设锁定状态。 */
    @JsonIgnore
    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    /** 凭据不设过期时间。 */
    @JsonIgnore
    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    /** 启用状态由用户 status 字段在加载时校验。 */
    @JsonIgnore
    @Override
    public boolean isEnabled() {
        return true;
    }
}

