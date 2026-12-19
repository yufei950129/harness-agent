package com.harness.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** MinIO 对象存储配置。 */
@ConfigurationProperties(prefix = "harness.storage")
public class StorageProperties {

    /** 是否启用对象存储。 */
    private boolean enabled = true;
    /** MinIO 服务地址。 */
    private String endpoint = "http://localhost:9000";
    /** 访问密钥。 */
    private String accessKey = "minioadmin";
    /** 密钥。 */
    private String secretKey = "minioadmin";
    /** 桶名。 */
    private String bucket = "harness-artifacts";

    /** 返回是否启用对象存储。 */
    public boolean isEnabled() {
        return enabled;
    }

    /** 设置是否启用对象存储。 */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** 返回 MinIO 服务地址。 */
    public String getEndpoint() {
        return endpoint;
    }

    /** 设置 MinIO 服务地址。 */
    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    /** 返回访问密钥。 */
    public String getAccessKey() {
        return accessKey;
    }

    /** 设置访问密钥。 */
    public void setAccessKey(String accessKey) {
        this.accessKey = accessKey;
    }

    /** 返回密钥。 */
    public String getSecretKey() {
        return secretKey;
    }

    /** 设置密钥。 */
    public void setSecretKey(String secretKey) {
        this.secretKey = secretKey;
    }

    /** 返回桶名。 */
    public String getBucket() {
        return bucket;
    }

    /** 设置桶名。 */
    public void setBucket(String bucket) {
        this.bucket = bucket;
    }
}
