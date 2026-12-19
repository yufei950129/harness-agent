package com.harness.agent.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code harness.auth.*} 认证配置。 */
@ConfigurationProperties(prefix = "harness.auth")
public class AuthProperties {

    /** JWT 签名密钥。 */
    private String secret = "change-me-in-production";
    /** Token 有效期（秒）。 */
    private long expirySeconds = 86400;

    /** 返回签名密钥。 */
    public String getSecret() {
        return secret;
    }

    /** 设置签名密钥。 */
    public void setSecret(String secret) {
        this.secret = secret;
    }

    /** 返回有效期。 */
    public long getExpirySeconds() {
        return expirySeconds;
    }

    /** 设置有效期。 */
    public void setExpirySeconds(long expirySeconds) {
        this.expirySeconds = expirySeconds;
    }
}
