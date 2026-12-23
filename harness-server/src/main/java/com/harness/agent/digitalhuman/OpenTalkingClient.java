package com.harness.agent.digitalhuman;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harness.agent.config.DigitalHumanProperties;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** 访问 OpenTalking API 的 HTTP 客户端。 */
@Component
public class OpenTalkingClient {

    public record RuntimeStatus(
            boolean available,
            String baseUrl,
            String message,
            String engine,
            String model,
            String defaultAvatarId,
            long activeSessions,
            List<String> models,
            List<String> ttsProviders) {}

    public record VoicePreset(
            String id,
            String name,
            String gender,
            String locale,
            String description,
            List<String> tags,
            String provider) {}

    public record VoiceCatalog(
            String engine,
            String defaultVoice,
            List<VoicePreset> voices,
            boolean supportsRate,
            boolean supportsPitch,
            boolean supportsVolume,
            boolean supportsPreview) {}

    public record AvatarItem(
            String avatarId,
            String name,
            String description,
            String modelType,
            String status,
            String createdAt,
            String updatedAt,
            boolean custom,
            boolean hasPreviewVideo,
            String personMode,
            int width,
            int height) {}

    public record AvatarCreateResult(String avatarId, String taskId) {}

    public record VoiceCloneResult(
            long entryId,
            String voiceId,
            String provider,
            String targetModel,
            String displayLabel) {}

    public record PreviewAudio(byte[] body, String contentType) {}

    private final DigitalHumanProperties properties;
    private final ObjectMapper objectMapper;
    private final HttpClient http;
    private static final long AVATAR_THUMBNAIL_CACHE_MILLIS = 10 * 60 * 1000L;
    private static final int AVATAR_THUMBNAIL_CACHE_LIMIT = 128;
    private final Map<String, CachedThumbnail> avatarThumbnails = new ConcurrentHashMap<>();

    private record CachedThumbnail(byte[] body, long expiresAt) {}

    public OpenTalkingClient(DigitalHumanProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.http =
                HttpClient.newBuilder()
                        .connectTimeout(Duration.ofSeconds(Math.max(1, properties.getConnectTimeoutSeconds())))
                        .build();
    }

    public String baseUrl() {
        String value = properties.getBaseUrl() == null ? "" : properties.getBaseUrl().trim();
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        return value;
    }

    private void ensureEnabled() {
        if (!properties.isEnabled()) {
            throw new DigitalHumanException(HttpStatus.SERVICE_UNAVAILABLE, "数字人服务未启用");
        }
        if (baseUrl().isEmpty()) {
            throw new DigitalHumanException(HttpStatus.SERVICE_UNAVAILABLE, "未配置 OpenTalking 服务地址");
        }
    }

    public RuntimeStatus status() {
        String base = baseUrl();
        if (!properties.isEnabled()) {
            return new RuntimeStatus(false, base, "数字人服务未启用", "", "", "", 0, List.of(), List.of());
        }
        try {
            // /health 已包含默认模型与 TTS 引擎；避免再串行访问 /models、/avatars，
            // 防止公网隧道抖动时管理页在多个往返后超过前端超时。
            JsonNode health = getJson("/health", properties.getRequestTimeoutSeconds());
            String defaultModel = health.path("default_model").asText("");
            List<String> connectedModels = defaultModel.isBlank() ? List.of() : List.of(defaultModel);
            String engine =
                    health.path("tts_default_provider")
                            .asText(health.path("tts_provider").asText("edge"));
            List<String> ttsProviders = new ArrayList<>();
            JsonNode providerNodes = health.path("tts_enabled_providers");
            if (providerNodes.isArray()) {
                for (JsonNode item : providerNodes) {
                    String provider = item.asText("").trim().toLowerCase(Locale.ROOT);
                    if (!provider.isBlank() && !ttsProviders.contains(provider)) ttsProviders.add(provider);
                }
            }
            if (ttsProviders.isEmpty() && !engine.isBlank()) ttsProviders.add(engine);
            return new RuntimeStatus(
                    true,
                    base,
                    "OpenTalking 服务已连接",
                    engine,
                    defaultModel,
                    "companion",
                    0,
                    connectedModels,
                    List.copyOf(ttsProviders));
        } catch (RuntimeException error) {
            String detail = error.getMessage() == null ? "OpenTalking 服务暂不可用" : error.getMessage();
            return new RuntimeStatus(false, base, detail, "", "", "", 0, List.of(), List.of());
        }
    }

    public VoiceCatalog voices() {
        JsonNode root = getJson("/voices", properties.getRequestTimeoutSeconds());
        List<VoicePreset> voices = new ArrayList<>(defaultEdgeVoices());
        Set<String> seen = new HashSet<>();
        for (VoicePreset preset : voices) seen.add(preset.provider() + ":" + preset.id());
        JsonNode items = root.isArray() ? root : root.path("items");
        if (items.isArray()) {
            for (JsonNode item : items) {
                String provider = item.path("provider").asText("");
                String voiceId = item.path("voice_id").asText("");
                String source = item.path("source").asText("");
                String targetModel = item.path("target_model").asText("");
                if (voiceId.isBlank()) continue;
                String key = provider.toLowerCase(Locale.ROOT) + ":" + voiceId;
                if (!seen.add(key)) continue;
                List<String> tags = new ArrayList<>();
                if (!source.isBlank()) tags.add(source);
                if (!provider.isBlank()) tags.add(provider);
                voices.add(
                        new VoicePreset(
                                voiceId,
                                item.path("display_label").asText(voiceId),
                                "clone".equalsIgnoreCase(source) ? "克隆" : "系统",
                                provider,
                                targetModel.isBlank() ? provider : targetModel,
                                List.copyOf(tags),
                                provider));
            }
        }
        return new VoiceCatalog(
                "edge",
                "zh-CN-XiaoxiaoNeural",
                List.copyOf(voices),
                false,
                false,
                false,
                true);
    }

    public PreviewAudio previewVoice(String provider, String voiceId, String text) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("text", text);
        payload.put("voice", voiceId);
        if (provider != null && !provider.isBlank()) payload.put("tts_provider", provider);
        HttpResponse<byte[]> response =
                send(
                        "POST",
                        "/tts/preview",
                        jsonBytes(payload),
                        "application/json",
                        properties.getPreviewTimeoutSeconds());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw mapError(response);
        }
        if (response.body() == null || response.body().length == 0) {
            throw new DigitalHumanException(HttpStatus.BAD_GATEWAY, "语音试听没有返回音频");
        }
        String contentType =
                response.headers()
                        .firstValue("Content-Type")
                        .filter(value -> !value.isBlank())
                        .orElse("audio/wav");
        return new PreviewAudio(response.body(), contentType);
    }

    public VoiceCloneResult cloneVoice(
            MultipartFile audio,
            String provider,
            String targetModel,
            String displayLabel,
            String promptText) {
        if (audio == null || audio.isEmpty()) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "请选择用于克隆音色的参考音频");
        }
        String boundary = "----HarnessOpenTalking" + UUID.randomUUID().toString().replace("-", "");
        byte[] multipart;
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            writeField(out, boundary, "provider", provider);
            writeField(out, boundary, "target_model", targetModel);
            writeField(out, boundary, "display_label", displayLabel);
            if (promptText != null && !promptText.isBlank()) {
                writeField(out, boundary, "prompt_text", promptText);
            }
            writeFile(
                    out,
                    boundary,
                    "audio",
                    audio.getOriginalFilename() == null ? "reference.wav" : audio.getOriginalFilename(),
                    audio.getContentType(),
                    audio.getBytes());
            out.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            multipart = out.toByteArray();
        } catch (IOException error) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "读取上传音频失败", error);
        }
        JsonNode data =
                parseJson(
                        send(
                                "POST",
                                "/voices/clone",
                                multipart,
                                "multipart/form-data; boundary=" + boundary,
                                properties.getUploadTimeoutSeconds()));
        return new VoiceCloneResult(
                data.path("entry_id").asLong(0),
                data.path("voice_id").asText(""),
                data.path("provider").asText(provider),
                data.path("target_model").asText(targetModel),
                data.path("display_label").asText(displayLabel));
    }

    public List<AvatarItem> listAvatars() {
        JsonNode root = getJson("/avatars", properties.getRequestTimeoutSeconds());
        List<AvatarItem> items = new ArrayList<>();
        JsonNode avatars = root.isArray() ? root : root.path("items");
        if (avatars.isArray()) {
            for (JsonNode item : avatars) {
                String id = item.path("id").asText("");
                if (id.isBlank()) continue;
                String name = item.path("name").isNull() ? id : item.path("name").asText(id);
                if (name.isBlank()) name = id;
                boolean custom = item.path("is_custom").asBoolean(false);
                String personMode = item.path("person_mode").asText("single");
                int width = item.path("width").asInt(0);
                int height = item.path("height").asInt(0);
                String description =
                        ("double".equals(personMode) ? "双人模式" : "单人模式")
                                + " · "
                                + (custom ? "自定义形象" : "内置形象")
                                + (width > 0 && height > 0 ? " · " + width + "×" + height : "");
                items.add(
                        new AvatarItem(
                                id,
                                name,
                                description,
                                item.path("model_type").asText(""),
                                "completed",
                                "",
                                "",
                                custom,
                                item.path("has_preview_video").asBoolean(false),
                                personMode,
                                width,
                                height));
            }
        }
        return List.copyOf(items);
    }

    public AvatarCreateResult createAvatar(
            MultipartFile videoFile,
            String baseAvatarId,
            String name,
            String modelType,
            String personMode,
            boolean removeBackground) {
        if (videoFile == null || videoFile.isEmpty()) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "请选择用于定制数字人的视频文件");
        }
        String baseId = baseAvatarId == null ? "" : baseAvatarId.trim();
        if (baseId.isEmpty()) {
            List<AvatarItem> avatars = listAvatars();
            baseId =
                    avatars.stream()
                            .filter(item -> modelType.equalsIgnoreCase(item.modelType()))
                            .map(AvatarItem::avatarId)
                            .findFirst()
                            .orElseGet(() -> avatars.isEmpty() ? "" : avatars.get(0).avatarId());
        }
        if (baseId.isEmpty()) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "OpenTalking 资产库为空，无法创建定制形象");
        }
        String boundary = "----HarnessOpenTalking" + UUID.randomUUID().toString().replace("-", "");
        byte[] multipart;
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            writeField(out, boundary, "base_avatar_id", baseId);
            writeField(out, boundary, "name", name);
            writeField(out, boundary, "model", modelType);
            writeField(out, boundary, "person_mode", personMode == null || personMode.isBlank() ? "single" : personMode);
            writeField(out, boundary, "remove_background", String.valueOf(removeBackground));
            writeFile(
                    out,
                    boundary,
                    "video",
                    videoFile.getOriginalFilename() == null ? "avatar-video.mp4" : videoFile.getOriginalFilename(),
                    videoFile.getContentType(),
                    videoFile.getBytes());
            out.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
            multipart = out.toByteArray();
        } catch (IOException error) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "读取上传视频失败", error);
        }
        JsonNode data =
                parseJson(
                        send(
                                "POST",
                                "/avatars/custom",
                                multipart,
                                "multipart/form-data; boundary=" + boundary,
                                properties.getUploadTimeoutSeconds()));
        return new AvatarCreateResult(data.path("id").asText(""), "");
    }

    public void updateAvatarPersonMode(String avatarId, String personMode) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("person_mode", personMode);
        parseJson(
                send(
                        "PATCH",
                        "/avatars/" + pathSegment(avatarId) + "/person-mode",
                        jsonBytes(payload),
                        "application/json",
                        properties.getRequestTimeoutSeconds()));
        evictThumbnail(avatarId);
    }

    public void deleteAvatar(String avatarId) {
        parseJson(
                send(
                        "DELETE",
                        "/avatars/" + pathSegment(avatarId),
                        null,
                        "application/json",
                        properties.getRequestTimeoutSeconds()));
        evictThumbnail(avatarId);
    }

    public byte[] avatarThumbnail(String avatarId) {
        String cacheKey = avatarId == null ? "" : avatarId.trim();
        long now = System.currentTimeMillis();
        CachedThumbnail cached = avatarThumbnails.get(cacheKey);
        if (cached != null && cached.expiresAt() > now) {
            return cached.body();
        }
        HttpResponse<byte[]> response =
                send(
                        "GET",
                        "/avatars/" + pathSegment(avatarId) + "/preview",
                        null,
                        "application/json, image/*",
                        properties.getRequestTimeoutSeconds());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw mapError(response);
        }
        if (response.body() == null || response.body().length == 0) {
            throw new DigitalHumanException(HttpStatus.NOT_FOUND, "当前形象还没有预览图");
        }
        byte[] bytes = response.body();
        if (avatarThumbnails.size() >= AVATAR_THUMBNAIL_CACHE_LIMIT) {
            avatarThumbnails.clear();
        }
        avatarThumbnails.put(
                cacheKey,
                new CachedThumbnail(bytes, System.currentTimeMillis() + AVATAR_THUMBNAIL_CACHE_MILLIS));
        return bytes;
    }

    private void evictThumbnail(String avatarId) {
        if (avatarId != null) avatarThumbnails.remove(avatarId.trim());
    }

    private JsonNode getJson(String path, int timeoutSeconds) {
        return parseJson(send("GET", path, null, "application/json", timeoutSeconds));
    }

    private static List<VoicePreset> defaultEdgeVoices() {
        return List.of(
                new VoicePreset("zh-CN-XiaoxiaoNeural", "晓晓", "女", "普通话", "温柔自然，适合日常陪伴与对话", List.of("推荐"), "edge"),
                new VoicePreset("zh-CN-XiaoyiNeural", "晓伊", "女", "普通话", "活泼亲切，适合客服与讲解", List.of("活泼"), "edge"),
                new VoicePreset("zh-CN-YunxiNeural", "云希", "男", "普通话", "阳光清朗，适合年轻助手", List.of("阳光"), "edge"),
                new VoicePreset("zh-CN-YunxiaNeural", "云夏", "男", "普通话", "少年清澈，适合活力型数字人", List.of("默认"), "edge"),
                new VoicePreset("zh-CN-YunyangNeural", "云扬", "男", "普通话", "专业沉稳，适合新闻与商务播报", List.of("专业"), "edge"),
                new VoicePreset("zh-CN-YunjianNeural", "云健", "男", "普通话", "激昂有力，适合解说与演讲", List.of("解说"), "edge"));
    }

    private JsonNode parseJson(HttpResponse<byte[]> response) {
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw mapError(response);
        }
        try {
            JsonNode root = objectMapper.readTree(response.body());
            if (root == null || (!root.isObject() && !root.isArray())) {
                throw new DigitalHumanException(HttpStatus.BAD_GATEWAY, "OpenTalking 返回了无法解析的结果");
            }
            return root;
        } catch (DigitalHumanException error) {
            throw error;
        } catch (IOException error) {
            throw new DigitalHumanException(HttpStatus.BAD_GATEWAY, "OpenTalking 返回了无法解析的结果", error);
        }
    }

    private DigitalHumanException mapError(HttpResponse<byte[]> response) {
        String message = "";
        try {
            if (response.body() != null && response.body().length > 0) {
                JsonNode root = objectMapper.readTree(response.body());
                JsonNode detail = root.path("detail");
                if (detail.isTextual()) {
                    message = detail.asText("");
                } else if (detail.isArray() && !detail.isEmpty()) {
                    message = detail.get(0).path("msg").asText("");
                }
                if (message.isBlank()) message = root.path("message").asText(root.path("msg").asText(""));
            }
        } catch (Exception ignored) {
            // 非 JSON 错误响应使用通用提示。
        }
        if (message.isBlank()) {
            message = switch (response.statusCode()) {
                case 400, 413, 415, 422 -> "OpenTalking 请求参数有误";
                case 404 -> "OpenTalking 资源不存在";
                case 409 -> "OpenTalking 会话状态冲突，请稍后重试";
                case 503 -> "OpenTalking 服务暂不可用";
                case 504 -> "OpenTalking 上游请求超时";
                default -> "OpenTalking 服务调用失败（HTTP " + response.statusCode() + "）";
            };
        }
        HttpStatus status = switch (response.statusCode()) {
            case 400, 409, 413, 415, 422 -> HttpStatus.BAD_REQUEST;
            case 401, 403 -> HttpStatus.FORBIDDEN;
            case 404 -> HttpStatus.NOT_FOUND;
            case 503 -> HttpStatus.SERVICE_UNAVAILABLE;
            case 504 -> HttpStatus.GATEWAY_TIMEOUT;
            default -> HttpStatus.BAD_GATEWAY;
        };
        return new DigitalHumanException(status, message);
    }

    private HttpResponse<byte[]> send(
            String method, String path, byte[] body, String contentType, int timeoutSeconds) {
        ensureEnabled();
        URI uri;
        try {
            uri = URI.create(baseUrl() + path);
        } catch (IllegalArgumentException error) {
            throw new DigitalHumanException(HttpStatus.SERVICE_UNAVAILABLE, "OpenTalking 服务地址配置不正确");
        }
        HttpRequest.Builder builder =
                HttpRequest.newBuilder(uri)
                        .timeout(Duration.ofSeconds(Math.max(3, timeoutSeconds)))
                        .header("Accept", "application/json, audio/*, image/*");
        if (contentType != null && !contentType.isBlank()) {
            builder.header("Content-Type", contentType);
        }
        if ("GET".equals(method)) {
            builder.GET();
        } else if ("DELETE".equals(method)) {
            builder.DELETE();
        } else if ("PUT".equals(method) || "PATCH".equals(method)) {
            builder.method(
                    method,
                    HttpRequest.BodyPublishers.ofByteArray(body == null ? new byte[0] : body));
        } else {
            builder.POST(HttpRequest.BodyPublishers.ofByteArray(body == null ? new byte[0] : body));
        }
        try {
            return http.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (HttpTimeoutException error) {
            throw new DigitalHumanException(HttpStatus.GATEWAY_TIMEOUT, "OpenTalking 请求超时", error);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new DigitalHumanException(HttpStatus.SERVICE_UNAVAILABLE, "OpenTalking 请求已中断", error);
        } catch (IOException error) {
            throw new DigitalHumanException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "无法连接本地 OpenTalking 服务，请确认服务已启动（" + baseUrl() + "）",
                    error);
        }
    }

    private byte[] jsonBytes(Object value) {
        try {
            return objectMapper.writeValueAsBytes(value);
        } catch (IOException error) {
            throw new DigitalHumanException(HttpStatus.INTERNAL_SERVER_ERROR, "数字人配置序列化失败", error);
        }
    }

    private String pathSegment(String value) {
        String safe = value == null ? "" : value.trim();
        if (safe.isEmpty()) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "标识不能为空");
        }
        return URLEncoder.encode(safe, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static void writeField(ByteArrayOutputStream out, String boundary, String name, String value)
            throws IOException {
        out.write(
                ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n")
                        .getBytes(StandardCharsets.UTF_8));
        out.write(value == null ? new byte[0] : value.getBytes(StandardCharsets.UTF_8));
        out.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    private static void writeFile(
            ByteArrayOutputStream out,
            String boundary,
            String name,
            String filename,
            String contentType,
            byte[] bytes)
            throws IOException {
        String safeFilename = filename == null ? "upload.bin" : filename.replaceAll("[\r\n\"/\\\\]", "_");
        String safeContentType =
                contentType == null || contentType.isBlank()
                        ? "application/octet-stream"
                        : contentType.toLowerCase(Locale.ROOT);
        out.write(
                ("--" + boundary
                                + "\r\nContent-Disposition: form-data; name=\"" + name
                                + "\"; filename=\"" + safeFilename + "\"\r\nContent-Type: " + safeContentType
                                + "\r\n\r\n")
                        .getBytes(StandardCharsets.UTF_8));
        out.write(bytes);
        out.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }
}
