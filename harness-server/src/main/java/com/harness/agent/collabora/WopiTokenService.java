package com.harness.agent.collabora;

import com.harness.agent.auth.AuthProperties;
import com.harness.agent.config.CollaboraProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;
import java.util.function.LongSupplier;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** 为 Collabora 生成短时、单文件、只读或可写 WOPI access token。 */
@Service
public class WopiTokenService {

    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder DECODER = Base64.getUrlDecoder();

    private final CollaboraProperties properties;
    private final String secret;
    private final LongSupplier clockMillis;

    @Autowired
    public WopiTokenService(CollaboraProperties properties, AuthProperties authProperties) {
        this(properties, authProperties, System::currentTimeMillis);
    }

    WopiTokenService(
            CollaboraProperties properties,
            AuthProperties authProperties,
            LongSupplier clockMillis) {
        this.properties = properties;
        String configured = properties.getTokenSecret();
        this.secret =
                configured == null || configured.isBlank()
                        ? authProperties.getSecret()
                        : configured;
        this.clockMillis = clockMillis;
    }

    /** 签发 token，任何字段变化都会产生不同的受保护载荷。 */
    public IssuedToken issue(
            String fileId,
            String sessionId,
            String artifactId,
            String username,
            boolean writable) {
        return issue(fileId, sessionId, artifactId, username, writable, "");
    }

    public IssuedToken issue(
            String fileId,
            String sessionId,
            String artifactId,
            String username,
            boolean writable,
            String publicOrigin) {
        return issue(
                fileId,
                sessionId,
                artifactId,
                username,
                writable,
                publicOrigin,
                ResourceType.ARTIFACT);
    }

    /** 签发带资源类型的 WOPI token，个人文档与聊天产物使用不同的资源域。 */
    public IssuedToken issue(
            String fileId,
            String sessionId,
            String artifactId,
            String username,
            boolean writable,
            String publicOrigin,
            ResourceType resourceType) {
        long now = clockMillis.getAsLong();
        long expiresAtMillis = now + Duration.ofSeconds(properties.getTokenTtlSeconds()).toMillis();
        String payload =
                join(
                        fileId,
                        sessionId,
                        artifactId,
                        username,
                        Long.toString(expiresAtMillis),
                        Boolean.toString(writable),
                        publicOrigin == null ? "" : publicOrigin,
                        (resourceType == null ? ResourceType.ARTIFACT : resourceType).name());
        String encodedPayload = ENCODER.encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String signature = sign(encodedPayload);
        return new IssuedToken(encodedPayload + "." + signature, expiresAtMillis);
    }

    /** 校验 token、请求的文件 ID 和有效期。 */
    public WopiClaims verify(String token, String requestedFileId) {
        if (token == null || token.isBlank()) {
            throw unauthorized("缺少 WOPI 访问令牌");
        }
        int dot = token.indexOf('.');
        if (dot <= 0 || dot != token.lastIndexOf('.')) {
            throw unauthorized("WOPI 访问令牌格式错误");
        }
        String encodedPayload = token.substring(0, dot);
        String suppliedSignature = token.substring(dot + 1);
        byte[] supplied = suppliedSignature.getBytes(StandardCharsets.US_ASCII);
        byte[] expected = sign(encodedPayload).getBytes(StandardCharsets.US_ASCII);
        if (!MessageDigest.isEqual(supplied, expected)) {
            throw unauthorized("WOPI 访问令牌签名无效");
        }
        String decoded;
        try {
            decoded = new String(DECODER.decode(encodedPayload), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException error) {
            throw unauthorized("WOPI 访问令牌编码错误");
        }
        String[] parts = decoded.split("\n", -1);
        if (parts.length < 6 || parts.length > 8) {
            throw unauthorized("WOPI 访问令牌载荷错误");
        }
        long expiresAt;
        try {
            expiresAt = Long.parseLong(parts[4]);
        } catch (NumberFormatException error) {
            throw unauthorized("WOPI 访问令牌有效期错误");
        }
        if (clockMillis.getAsLong() > expiresAt) {
            throw unauthorized("WOPI 访问令牌已过期");
        }
        if (requestedFileId == null || !MessageDigest.isEqual(
                parts[0].getBytes(StandardCharsets.UTF_8),
                requestedFileId.getBytes(StandardCharsets.UTF_8))) {
            throw unauthorized("WOPI 访问令牌与文件不匹配");
        }
        boolean writable = Boolean.parseBoolean(parts[5]);
        String publicOrigin = parts.length == 7 ? parts[6] : "";
        ResourceType resourceType = ResourceType.ARTIFACT;
        if (parts.length == 8) {
            publicOrigin = parts[6];
            try {
                resourceType = ResourceType.valueOf(parts[7]);
            } catch (IllegalArgumentException error) {
                throw unauthorized("WOPI 访问令牌资源类型错误");
            }
        }
        return new WopiClaims(
                parts[0],
                parts[1],
                parts[2],
                parts[3],
                expiresAt,
                writable,
                publicOrigin,
                resourceType);
    }

    private String sign(String encodedPayload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return ENCODER.encodeToString(
                    mac.doFinal(encodedPayload.getBytes(StandardCharsets.US_ASCII)));
        } catch (Exception error) {
            throw new IllegalStateException("无法签发 WOPI 访问令牌", error);
        }
    }

    private static String join(String... values) {
        for (String value : values) {
            if (value == null || value.indexOf('\n') >= 0) {
                throw new IllegalArgumentException("WOPI 令牌字段不合法");
            }
        }
        return String.join("\n", values);
    }

    private static WopiException unauthorized(String message) {
        return new WopiException(HttpStatus.UNAUTHORIZED, message);
    }

    public record IssuedToken(String token, long expiresAtMillis) {}

    /** WOPI 托管的资源域。 */
    public enum ResourceType {
        ARTIFACT,
        MY_DOCUMENT,
        KNOWLEDGE_DOCUMENT
    }

    public record WopiClaims(
            String fileId,
            String sessionId,
            String artifactId,
            String username,
            long expiresAtMillis,
            boolean writable,
            String publicOrigin,
            ResourceType resourceType) {
        /** 兼容旧版七字段调用与测试。 */
        public WopiClaims(
                String fileId,
                String sessionId,
                String artifactId,
                String username,
                long expiresAtMillis,
                boolean writable,
                String publicOrigin) {
            this(
                    fileId,
                    sessionId,
                    artifactId,
                    username,
                    expiresAtMillis,
                    writable,
                    publicOrigin,
                    ResourceType.ARTIFACT);
        }

        /** 兼容旧版六字段调用与测试。 */
        public WopiClaims(
                String fileId,
                String sessionId,
                String artifactId,
                String username,
                long expiresAtMillis,
                boolean writable) {
            this(
                    fileId,
                    sessionId,
                    artifactId,
                    username,
                    expiresAtMillis,
                    writable,
                    "",
                    ResourceType.ARTIFACT);
        }
    }
}
