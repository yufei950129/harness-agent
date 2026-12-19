package com.harness.agent.collabora;

import com.harness.agent.config.CollaboraProperties;
import java.util.List;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

/** 使用 Redis 原子保存 WOPI 文档编辑锁，支持多后端副本共享。 */
@Service
public class WopiLockService {

    private static final String PREFIX = "harness:wopi:lock:";

    private static final DefaultRedisScript<String> LOCK_SCRIPT =
            new DefaultRedisScript<>(
                    "if redis.call('exists', KEYS[1]) == 0 then "
                            + "redis.call('psetex', KEYS[1], ARGV[2], ARGV[1]); return 'OK' "
                            + "end; local current = redis.call('get', KEYS[1]); "
                            + "if current == ARGV[1] then redis.call('pexpire', KEYS[1], ARGV[2]); "
                            + "return 'OK' end; return current",
                    String.class);

    private static final DefaultRedisScript<String> REFRESH_SCRIPT =
            new DefaultRedisScript<>(
                    "local current = redis.call('get', KEYS[1]); if current == ARGV[1] then "
                            + "redis.call('pexpire', KEYS[1], ARGV[2]); return 'OK' end; "
                            + "return current or ''",
                    String.class);

    private static final DefaultRedisScript<String> RELEASE_SCRIPT =
            new DefaultRedisScript<>(
                    "local current = redis.call('get', KEYS[1]); if current == ARGV[1] then "
                            + "redis.call('del', KEYS[1]); return 'OK' end; return current or ''",
                    String.class);

    private static final DefaultRedisScript<String> CHANGE_SCRIPT =
            new DefaultRedisScript<>(
                    "local current = redis.call('get', KEYS[1]); if current == ARGV[1] then "
                            + "redis.call('psetex', KEYS[1], ARGV[3], ARGV[2]); return 'OK' end; "
                            + "return current or ''",
                    String.class);

    private final StringRedisTemplate redis;
    private final CollaboraProperties properties;

    public WopiLockService(StringRedisTemplate redis, CollaboraProperties properties) {
        this.redis = redis;
        this.properties = properties;
    }

    public LockOutcome lock(String fileId, String requestedLock) {
        if (blank(requestedLock)) {
            return new LockOutcome(false, get(fileId));
        }
        String result =
                redis.execute(
                        LOCK_SCRIPT,
                        List.of(key(fileId)),
                        requestedLock,
                        ttlMillis());
        return outcome(result);
    }

    public LockOutcome refresh(String fileId, String requestedLock) {
        if (blank(requestedLock)) {
            return new LockOutcome(false, get(fileId));
        }
        String result =
                redis.execute(
                        REFRESH_SCRIPT,
                        List.of(key(fileId)),
                        requestedLock,
                        ttlMillis());
        return outcome(result);
    }

    public LockOutcome unlock(String fileId, String requestedLock) {
        if (blank(requestedLock)) {
            return new LockOutcome(false, get(fileId));
        }
        String result =
                redis.execute(RELEASE_SCRIPT, List.of(key(fileId)), requestedLock);
        return outcome(result);
    }

    public LockOutcome change(String fileId, String oldLock, String newLock) {
        if (blank(oldLock) || blank(newLock)) {
            return new LockOutcome(false, get(fileId));
        }
        String result =
                redis.execute(
                        CHANGE_SCRIPT,
                        List.of(key(fileId)),
                        oldLock,
                        newLock,
                        ttlMillis());
        return outcome(result);
    }

    public LockOutcome check(String fileId, String requestedLock) {
        String current = get(fileId);
        boolean matches =
                !blank(requestedLock)
                        && !blank(current)
                        && current.getBytes(java.nio.charset.StandardCharsets.UTF_8).length
                                == requestedLock.getBytes(java.nio.charset.StandardCharsets.UTF_8).length
                        && java.security.MessageDigest.isEqual(
                                current.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                                requestedLock.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return new LockOutcome(matches, current);
    }

    public String get(String fileId) {
        String current = redis.opsForValue().get(key(fileId));
        return current == null ? "" : current;
    }

    private String ttlMillis() {
        return Long.toString(Math.max(1, properties.getLockTtlSeconds()) * 1000L);
    }

    private static LockOutcome outcome(String result) {
        return "OK".equals(result)
                ? new LockOutcome(true, "")
                : new LockOutcome(false, result == null ? "" : result);
    }

    private static String key(String fileId) {
        return PREFIX + fileId;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    public record LockOutcome(boolean acquired, String currentLock) {}
}
