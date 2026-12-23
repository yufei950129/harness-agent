package com.harness.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** OpenTalking 数字人服务配置。 */
@ConfigurationProperties(prefix = "harness.digital-human")
public class DigitalHumanProperties {

    /** 是否允许系统调用数字人服务。 */
    private boolean enabled = true;
    /** OpenTalking HTTP/WebRTC 服务地址。 */
    private String baseUrl = "http://localhost:8210";
    /** 调用数字人管理接口的连接超时（秒）。 */
    private int connectTimeoutSeconds = 5;
    /** 常规数字人接口请求超时（秒）。 */
    private int requestTimeoutSeconds = 30;
    /** 上传视频并生成形象任务的超时（秒）。 */
    private int uploadTimeoutSeconds = 180;
    /** 语音试听请求超时（秒）。 */
    private int previewTimeoutSeconds = 45;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public int getConnectTimeoutSeconds() {
        return connectTimeoutSeconds;
    }

    public void setConnectTimeoutSeconds(int connectTimeoutSeconds) {
        this.connectTimeoutSeconds = connectTimeoutSeconds;
    }

    public int getRequestTimeoutSeconds() {
        return requestTimeoutSeconds;
    }

    public void setRequestTimeoutSeconds(int requestTimeoutSeconds) {
        this.requestTimeoutSeconds = requestTimeoutSeconds;
    }

    public int getUploadTimeoutSeconds() {
        return uploadTimeoutSeconds;
    }

    public void setUploadTimeoutSeconds(int uploadTimeoutSeconds) {
        this.uploadTimeoutSeconds = uploadTimeoutSeconds;
    }

    public int getPreviewTimeoutSeconds() {
        return previewTimeoutSeconds;
    }

    public void setPreviewTimeoutSeconds(int previewTimeoutSeconds) {
        this.previewTimeoutSeconds = previewTimeoutSeconds;
    }
}
