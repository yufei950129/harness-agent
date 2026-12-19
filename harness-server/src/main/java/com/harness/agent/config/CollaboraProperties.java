package com.harness.agent.config;

import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Collabora Online / WOPI 集成配置。 */
@ConfigurationProperties(prefix = "harness.collabora")
public class CollaboraProperties {

    /** 是否启用在线 Office 编辑。 */
    private boolean enabled;
    /** 后端访问 Collabora 容器的 WOPI discovery 地址。 */
    private String discoveryUrl = "http://collabora:9980/hosting/discovery";
    /** 浏览器访问 Collabora 的公开源站，例如 http://123.206.126.189。 */
    private String publicUrl = "";
    /** 可选：浏览器加载 cool.html 的基地址；为空时与 publicUrl 相同。 */
    private String browserBaseUrl = "";
    /** Collabora 容器访问本后端的 WOPI 基地址。 */
    private String wopiBaseUrl = "http://backend:8080/api/wopi";
    /** WOPI 签名密钥；留空时使用登录 JWT 的签名密钥。 */
    private String tokenSecret = "";
    /** WOPI access token 有效期。 */
    private long tokenTtlSeconds = 3600;
    /** 单个文档编辑锁的有效期。 */
    private long lockTtlSeconds = 1800;
    /** 允许在线编辑的单个文件最大字节数。 */
    private long maxFileBytes = 50L * 1024 * 1024;
    /** 本部署允许放进 Collabora 的扩展名。 */
    private Set<String> editableExtensions =
            Set.of(
                    "doc", "docx", "rtf", "odt",
                    "xls", "xlsx", "ods",
                    "ppt", "pptx", "odp",
                    "csv", "tsv");

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getDiscoveryUrl() {
        return discoveryUrl;
    }

    public void setDiscoveryUrl(String discoveryUrl) {
        this.discoveryUrl = discoveryUrl;
    }

    public String getPublicUrl() {
        return publicUrl;
    }

    public void setPublicUrl(String publicUrl) {
        this.publicUrl = publicUrl;
    }

    public String getBrowserBaseUrl() {
        return browserBaseUrl;
    }

    public void setBrowserBaseUrl(String browserBaseUrl) {
        this.browserBaseUrl = browserBaseUrl;
    }

    public String getWopiBaseUrl() {
        return wopiBaseUrl;
    }

    public void setWopiBaseUrl(String wopiBaseUrl) {
        this.wopiBaseUrl = wopiBaseUrl;
    }

    public String getTokenSecret() {
        return tokenSecret;
    }

    public void setTokenSecret(String tokenSecret) {
        this.tokenSecret = tokenSecret;
    }

    public long getTokenTtlSeconds() {
        return tokenTtlSeconds;
    }

    public void setTokenTtlSeconds(long tokenTtlSeconds) {
        this.tokenTtlSeconds = tokenTtlSeconds;
    }

    public long getLockTtlSeconds() {
        return lockTtlSeconds;
    }

    public void setLockTtlSeconds(long lockTtlSeconds) {
        this.lockTtlSeconds = lockTtlSeconds;
    }

    public long getMaxFileBytes() {
        return maxFileBytes;
    }

    public void setMaxFileBytes(long maxFileBytes) {
        this.maxFileBytes = maxFileBytes;
    }

    public Set<String> getEditableExtensions() {
        return editableExtensions;
    }

    public void setEditableExtensions(Set<String> editableExtensions) {
        this.editableExtensions =
                editableExtensions == null ? Set.of() : Set.copyOf(editableExtensions);
    }
}
