package com.harness.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Fun-ASR-Nano 本地语音识别服务配置。 */
@ConfigurationProperties(prefix = "harness.voice")
public class VoiceProperties {

    /** 是否启用服务端语音识别。 */
    private boolean enabled = true;
    /** 内部 Fun-ASR-Nano HTTP 服务地址。 */
    private String baseUrl = "http://localhost:8001";
    /** 可选内部鉴权令牌，通过 X-ASR-Token 传给模型服务。 */
    private String serviceToken = "";
    /** 连接模型服务的超时时间（秒）。 */
    private int connectTimeoutSeconds = 5;
    /** 单次转写请求的超时时间（秒）。 */
    private int requestTimeoutSeconds = 180;
    /** 浏览器单次录音允许的最大字节数。 */
    private long maxAudioBytes = 12L * 1024 * 1024;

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

    public String getServiceToken() {
        return serviceToken;
    }

    public void setServiceToken(String serviceToken) {
        this.serviceToken = serviceToken;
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

    public long getMaxAudioBytes() {
        return maxAudioBytes;
    }

    public void setMaxAudioBytes(long maxAudioBytes) {
        this.maxAudioBytes = maxAudioBytes;
    }
}
