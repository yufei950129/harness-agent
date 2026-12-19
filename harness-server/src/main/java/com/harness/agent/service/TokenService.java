package com.harness.agent.service;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;
import org.springframework.stereotype.Service;
import com.harness.agent.auth.AuthProperties;
import com.harness.agent.auth.JwtTokenProvider;
import com.harness.agent.auth.LoginUser;
import com.harness.agent.auth.LoginUserCache;
import com.harness.agent.repository.UserRepository;

/** RuoYi 风格 Token 服务：JWT 定位 Redis 会话，权限主体从 Redis 恢复。 */
@Service
public class TokenService {

    /** JDK 日志器。 */
    private static final Logger log = Logger.getLogger(TokenService.class.getName());
    /** 会话自动续期窗口（毫秒）。 */
    private static final long RENEW_WINDOW_MILLIS = 20 * 60 * 1000L;

    /** JWT 生成与校验提供方。 */
    private final JwtTokenProvider jwt;
    /** Redis 会话缓存。 */
    private final LoginUserCache cache;
    /** 认证配置。 */
    private final AuthProperties properties;
    /** 用户数据仓库。 */
    private final UserRepository users;
    /** 权限计算服务。 */
    private final UserPermissionService permissions;

    /** 注入令牌、缓存、配置与权限相关依赖。 */
    public TokenService(
            JwtTokenProvider jwt,
            LoginUserCache cache,
            AuthProperties properties,
            UserRepository users,
            UserPermissionService permissions) {
        this.jwt = jwt;
        this.cache = cache;
        this.properties = properties;
        this.users = users;
        this.permissions = permissions;
    }

    /** 创建 Redis 会话并签发 JWT。 */
    public String createToken(LoginUser loginUser) {
        String sessionId = UUID.randomUUID().toString();
        loginUser.setSessionId(sessionId);
        loginUser.setPasswordHash(null);
        refreshToken(loginUser);
        return jwt.generateToken(sessionId, loginUser.getUsername());
    }

    /** 从请求头解析并恢复登录用户。 */
    public LoginUser getLoginUser(HttpServletRequest request) {
        String token = resolveToken(request);
        if (token == null) {
            return null;
        }
        return jwt.validateToken(token)
                .map(claims -> cache.get(claims.sessionId()))
                .orElse(null);
    }

    /** 临近过期时自动续期会话。 */
    public void verifyToken(LoginUser loginUser) {
        long remaining = loginUser.getExpireTime() - System.currentTimeMillis();
        if (remaining <= RENEW_WINDOW_MILLIS) {
            refreshToken(loginUser);
        }
    }

    /** 刷新会话登录时间、过期时间并写回 Redis。 */
    public void refreshToken(LoginUser loginUser) {
        long now = System.currentTimeMillis();
        loginUser.setLoginTime(now);
        loginUser.setExpireTime(now + properties.getExpirySeconds() * 1000L);
        cache.save(loginUser, Duration.ofSeconds(properties.getExpirySeconds()));
    }

    /** 退出登录并删除 Redis 会话。 */
    public void logout(HttpServletRequest request) {
        String token = resolveToken(request);
        if (token == null) {
            return;
        }
        jwt.validateToken(token)
                .ifPresent(claims -> cache.delete(claims.sessionId()));
    }

    /** 强制下线指定用户的全部会话。 */
    public void invalidateUser(Long userId) {
        cache.deleteByUserId(userId);
    }

    /** 角色、菜单或用户权限变化后刷新在线会话。 */
    public void refreshAllSessions() {
        for (LoginUser loginUser : cache.all()) {
            try {
                users.findById(loginUser.getUserId())
                        .ifPresentOrElse(
                                user -> {
                                    if (!"0".equals(user.getStatus())) {
                                        cache.delete(loginUser.getSessionId());
                                        return;
                                    }
                                    loginUser.setRoles(permissions.rolePermissions(user));
                                    loginUser.setPermissions(permissions.menuPermissions(user));
                                    refreshToken(loginUser);
                                },
                                () -> cache.delete(loginUser.getSessionId()));
            } catch (Exception e) {
                log.log(
                        Level.WARNING,
                        "Failed to refresh permissions for session "
                                + loginUser.getSessionId(),
                        e);
            }
        }
    }

    /** 从 Authorization 请求头提取 Bearer 令牌。 */
    private static String resolveToken(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            return token.isEmpty() ? null : token;
        }
        return null;
    }
}

