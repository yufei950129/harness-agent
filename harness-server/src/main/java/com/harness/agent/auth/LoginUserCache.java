package com.harness.agent.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** 使用 JSON 将会话用户和权限保存到 Redis。 */
@Component
public class LoginUserCache {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(LoginUserCache.class);
    /** Redis 会话键前缀。 */
    private static final String PREFIX = "login_tokens:";

    /** Redis 字符串模板。 */
    private final StringRedisTemplate redis;
    /** JSON 序列化器。 */
    private final ObjectMapper mapper;

    /** 注入 Redis 模板与 JSON 序列化器。 */
    public LoginUserCache(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = redis;
        this.mapper = mapper;
    }

    /** 以指定 TTL 保存登录会话。 */
    public void save(LoginUser user, Duration ttl) {
        try {
            redis.opsForValue()
                    .set(key(user.getSessionId()), mapper.writeValueAsString(user), ttl);
        } catch (Exception e) {
            throw new IllegalStateException("保存登录会话失败", e);
        }
    }

    /** 按会话键读取登录用户，反序列化失败时清理脏数据。 */
    public LoginUser get(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return null;
        }
        String value = redis.opsForValue().get(key(sessionId));
        if (value == null) {
            return null;
        }
        try {
            return mapper.readValue(value, LoginUser.class);
        } catch (Exception e) {
            log.warn("Failed to deserialize login session {}", sessionId, e);
            redis.delete(key(sessionId));
            return null;
        }
    }

    /** 删除指定会话。 */
    public void delete(String sessionId) {
        if (sessionId != null && !sessionId.isBlank()) {
            redis.delete(key(sessionId));
        }
    }

    /** 读取全部在线会话用户。 */
    public List<LoginUser> all() {
        Set<String> keys = redis.keys(PREFIX + "*");
        if (keys == null || keys.isEmpty()) {
            return List.of();
        }
        List<LoginUser> users = new ArrayList<>();
        for (String key : keys) {
            String value = redis.opsForValue().get(key);
            if (value == null) {
                continue;
            }
            try {
                users.add(mapper.readValue(value, LoginUser.class));
            } catch (Exception e) {
                log.warn("Failed to deserialize login session key {}", key, e);
            }
        }
        return users;
    }

    /** 下线指定用户的全部会话。 */
    public void deleteByUserId(Long userId) {
        for (LoginUser user : all()) {
            if (userId.equals(user.getUserId())) {
                delete(user.getSessionId());
            }
        }
    }

    /** 拼接会话 Redis 键。 */
    private static String key(String sessionId) {
        return PREFIX + sessionId;
    }
}
