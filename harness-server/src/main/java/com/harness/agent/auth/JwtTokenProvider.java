package com.harness.agent.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * HMAC-SHA256 会话令牌。
 *
 * <p>JWT 只承载 Redis 会话键和用户名，不直接承载角色和权限。</p>
 */
public class JwtTokenProvider {

    /** HMAC-SHA256 签名密钥。 */
    private final SecretKeySpec key;
    /** 令牌有效期（秒）。 */
    private final long expirySeconds;

    /** 使用密钥与有效期构造令牌提供方。 */
    public JwtTokenProvider(String secret, long expirySeconds) {
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.expirySeconds = expirySeconds;
    }

    /** 生成携带会话键和用户名的签名令牌。 */
    public String generateToken(String sessionId, String username) {
        long exp = System.currentTimeMillis() / 1000 + expirySeconds;
        String payload =
                sessionId
                        + "."
                        + encode(username.getBytes(StandardCharsets.UTF_8))
                        + "."
                        + exp;
        return encode(payload.getBytes(StandardCharsets.UTF_8)) + "." + encode(sign(payload));
    }

    /** 校验签名与有效期，成功时返回令牌声明。 */
    public Optional<TokenClaims> validateToken(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 2) {
                return Optional.empty();
            }
            String payload = new String(decode(parts[0]), StandardCharsets.UTF_8);
            if (!MessageDigest.isEqual(sign(payload), decode(parts[1]))) {
                return Optional.empty();
            }
            String[] fields = payload.split("\\.", 3);
            if (fields.length != 3) {
                return Optional.empty();
            }
            long exp = Long.parseLong(fields[2]);
            if (exp < System.currentTimeMillis() / 1000) {
                return Optional.empty();
            }
            String username = new String(decode(fields[1]), StandardCharsets.UTF_8);
            return Optional.of(new TokenClaims(fields[0], username));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /** 计算 payload 的 HMAC-SHA256 签名。 */
    private byte[] sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", e);
        }
    }

    /** Base64 URL 安全编码。 */
    private String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** Base64 URL 安全解码。 */
    private byte[] decode(String value) {
        return Base64.getUrlDecoder().decode(value);
    }

    /** 令牌声明：Redis 会话键与用户名。 */
    public record TokenClaims(String sessionId, String username) {}
}
