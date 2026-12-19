package com.harness.agent.voice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harness.agent.config.VoiceProperties;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** 调用内部 Fun-ASR-Nano HTTP 服务的客户端。 */
@Component
public class FunAsrNanoClient {

    /** Fun-ASR-Nano 返回的单次转写结果。 */
    public record TranscriptionResult(
            String text, String language, double durationSeconds, long processingMs, String model) {}

    /** 语音识别配置。 */
    private final VoiceProperties properties;
    /** JSON 序列化器。 */
    private final ObjectMapper objectMapper;
    /** Java HTTP 客户端。 */
    private final HttpClient http;

    public FunAsrNanoClient(VoiceProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        int connectSeconds = Math.max(1, properties.getConnectTimeoutSeconds());
        this.http =
                HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(connectSeconds))
                        .build();
    }

    /** 将 WAV 录音发送给 Fun-ASR-Nano 服务并返回识别结果。 */
    public TranscriptionResult transcribe(byte[] wav, String language) {
        if (!properties.isEnabled()) {
            throw new VoiceException(HttpStatus.SERVICE_UNAVAILABLE, "语音识别服务未启用");
        }

        URI endpoint = endpoint(language);
        HttpRequest.Builder builder =
                HttpRequest.newBuilder(endpoint)
                        .timeout(Duration.ofSeconds(Math.max(5, properties.getRequestTimeoutSeconds())))
                        .header("Content-Type", "audio/wav")
                        .header("Accept", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(wav));
        String token = properties.getServiceToken();
        if (token != null && !token.isBlank()) {
            builder.header("X-ASR-Token", token.trim());
        }

        HttpResponse<String> response;
        try {
            response = http.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException error) {
            throw new VoiceException(
                    HttpStatus.GATEWAY_TIMEOUT, "语音识别超时，请缩短录音后重试");
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new VoiceException(HttpStatus.SERVICE_UNAVAILABLE, "语音识别已中断");
        } catch (IOException error) {
            throw new VoiceException(
                    HttpStatus.SERVICE_UNAVAILABLE, "语音识别服务暂不可用，请确认 Fun-ASR-Nano 服务已启动");
        }

        int status = response.statusCode();
        if (status < 200 || status >= 300) {
            throw mapError(status, errorMessage(response.body()));
        }

        try {
            JsonNode root = objectMapper.readTree(response.body());
            String text = root.path("text").asText("").trim();
            if (text.isBlank()) {
                throw new VoiceException(
                        HttpStatus.UNPROCESSABLE_ENTITY, "没有识别到有效文字，请靠近麦克风后重试");
            }
            return new TranscriptionResult(
                    text,
                    root.path("language").asText(language),
                    root.path("duration_seconds").asDouble(0),
                    root.path("processing_ms").asLong(0),
                    root.path("model").asText("Fun-ASR-Nano"));
        } catch (VoiceException error) {
            throw error;
        } catch (Exception error) {
            throw new VoiceException(HttpStatus.BAD_GATEWAY, "语音识别服务返回了无法解析的结果");
        }
    }

    private URI endpoint(String language) {
        String base = properties.getBaseUrl() == null ? "" : properties.getBaseUrl().trim();
        if (base.isEmpty()) {
            throw new VoiceException(HttpStatus.SERVICE_UNAVAILABLE, "未配置语音识别服务地址");
        }
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        String encodedLanguage = URLEncoder.encode(language, StandardCharsets.UTF_8);
        try {
            return URI.create(base + "/transcribe?language=" + encodedLanguage);
        } catch (IllegalArgumentException error) {
            throw new VoiceException(HttpStatus.SERVICE_UNAVAILABLE, "语音识别服务地址配置不正确");
        }
    }

    private VoiceException mapError(int status, String detail) {
        if (status == 401 || status == 403) {
            return new VoiceException(
                    HttpStatus.SERVICE_UNAVAILABLE, "语音识别服务鉴权失败，请检查内部服务令牌配置");
        }
        String message = detail == null ? "" : detail.trim();
        if (message.isEmpty()) {
            message = status == 503 ? "语音识别服务暂不可用，请稍后重试" : "语音识别失败，请稍后重试";
        }
        HttpStatus mapped =
                switch (status) {
                    case 400, 413, 415, 422 -> HttpStatus.BAD_REQUEST;
                    case 503 -> HttpStatus.SERVICE_UNAVAILABLE;
                    default -> HttpStatus.BAD_GATEWAY;
                };
        return new VoiceException(mapped, message);
    }

    private String errorMessage(String body) {
        if (body == null || body.isBlank()) return "";
        try {
            JsonNode root = objectMapper.readTree(body);
            String detail = root.path("detail").asText("").trim();
            if (!detail.isEmpty()) return detail;
            return root.path("message").asText("").trim();
        } catch (Exception ignored) {
            return "";
        }
    }
}
