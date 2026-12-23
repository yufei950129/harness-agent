package com.harness.agent.digitalhuman;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harness.agent.entity.DigitalHumanProfileEntity;
import com.harness.agent.repository.DigitalHumanProfileRepository;
import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 数字人配置的持久化、校验与默认配置管理。 */
@Service
public class DigitalHumanService {

    private static final Pattern IDENTIFIER =
            Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_.-]{1,63}$");
    private static final Pattern OPEN_TALKING_EDGE_VOICE =
            Pattern.compile("^[a-z]{2}-[A-Z]{2}-[A-Za-z0-9]+Neural$");
    private static final Pattern LEGACY_DEFAULT_AVATAR =
            Pattern.compile("^(?:wav2lip\\d*_avatar\\d+|my_avatar_\\d+)$");
    private static final Set<String> MODEL_TYPES =
            Set.of(
                    "quicktalk",
                    "wav2lip",
                    "musetalk",
                    "flashtalk",
                    "flashhead",
                    "fasterliveportrait",
                    "mock");
    private static final Set<String> TTS_PROVIDERS =
            Set.of(
                    "edge",
                    "elevenlabs",
                    "openai_compatible",
                    "xiaomi_mimo",
                    "dashscope",
                    "cosyvoice",
                    "sambert",
                    "local_cosyvoice",
                    "local_f5_tts",
                    "local_qwen3_tts",
                    "indextts",
                    "mock");

    public record ProfileView(
            Long id,
            String name,
            String description,
            String avatarId,
            String modelType,
            String ttsProvider,
            String voiceId,
            String voiceName,
            Integer voiceRate,
            Integer voicePitch,
            Integer voiceVolume,
            String extraConfig,
            Boolean enabled,
            Boolean defaultProfile,
            Integer sortOrder,
            String createdBy,
            String updatedBy,
            Instant createdAt,
            Instant updatedAt) {}

    public record ProfileInput(
            String name,
            String description,
            String avatarId,
            String modelType,
            String ttsProvider,
            String voiceId,
            String voiceName,
            Integer voiceRate,
            Integer voicePitch,
            Integer voiceVolume,
            String extraConfig,
            Boolean enabled,
            Integer sortOrder) {}

    public record ActiveProfile(
            Long id,
            String name,
            String avatarName,
            String avatarId,
            String modelType,
            String ttsProvider,
            String voiceId,
            String voiceName,
            Integer voiceRate,
            Integer voicePitch,
            Integer voiceVolume,
            String extraConfig) {}

    private final DigitalHumanProfileRepository profiles;
    private final OpenTalkingClient openTalking;
    private final ObjectMapper objectMapper;

    public DigitalHumanService(
            DigitalHumanProfileRepository profiles,
            OpenTalkingClient openTalking,
            ObjectMapper objectMapper) {
        this.profiles = profiles;
        this.openTalking = openTalking;
        this.objectMapper = objectMapper;
    }

    /** 首次启动创建 OpenTalking 默认配置，并把旧版数字人配置迁移到新引擎。 */
    @PostConstruct
    @Transactional
    void initialize() {
        if (profiles.count() > 0) {
            migrateLegacyProfiles();
            return;
        }
        DigitalHumanProfileEntity entity = new DigitalHumanProfileEntity();
        entity.setName("肥鱼数字人");
        entity.setDescription("OpenTalking 数字人，默认 QuickTalk 驱动与 Edge 中文音色");
        entity.setAvatarId("companion");
        entity.setModelType("quicktalk");
        entity.setTtsProvider("edge");
        entity.setVoiceId("zh-CN-XiaoxiaoNeural");
        entity.setVoiceName("晓晓");
        entity.setVoiceRate(0);
        entity.setVoicePitch(0);
        entity.setVoiceVolume(0);
        entity.setEnabled(true);
        entity.setDefaultProfile(true);
        entity.setSortOrder(0);
        entity.setCreatedBy("system");
        entity.setUpdatedBy("system");
        Instant now = Instant.now();
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        profiles.save(entity);
    }

    /** 保留已有配置，但移除其中无法再被 OpenTalking 识别的旧引擎和音色值。 */
    private void migrateLegacyProfiles() {
        for (DigitalHumanProfileEntity entity : profiles.findAllByOrderBySortOrderAscIdAsc()) {
            boolean changed = false;
            String avatarId = entity.getAvatarId() == null ? "" : entity.getAvatarId().trim();
            if (avatarId.isEmpty() || LEGACY_DEFAULT_AVATAR.matcher(avatarId).matches()) {
                entity.setAvatarId("companion");
                if ("wav2lip".equalsIgnoreCase(entity.getModelType())) {
                    entity.setModelType("quicktalk");
                }
                changed = true;
            }
            String modelType =
                    entity.getModelType() == null
                            ? ""
                            : entity.getModelType().trim().toLowerCase(Locale.ROOT);
            if (!MODEL_TYPES.contains(modelType)) {
                entity.setModelType("quicktalk");
                changed = true;
            }
            String provider =
                    entity.getTtsProvider() == null
                            ? ""
                            : entity.getTtsProvider().trim().toLowerCase(Locale.ROOT);
            if (!TTS_PROVIDERS.contains(provider)) {
                provider = "edge";
                entity.setTtsProvider(provider);
                changed = true;
            }
            String voiceId = entity.getVoiceId() == null ? "" : entity.getVoiceId().trim();
            if (voiceId.isEmpty()
                    || "zh_CN-huayan-medium".equals(voiceId)
                    || ("edge".equals(provider) && !OPEN_TALKING_EDGE_VOICE.matcher(voiceId).matches())) {
                entity.setVoiceId("zh-CN-XiaoxiaoNeural");
                entity.setVoiceName("晓晓");
                changed = true;
            }
            if (changed) {
                entity.setUpdatedAt(Instant.now());
                entity.setUpdatedBy("system-migration");
                profiles.save(entity);
            }
        }
    }

    public List<ProfileView> list() {
        return profiles.findAllByOrderBySortOrderAscIdAsc().stream().map(this::view).toList();
    }

    @Transactional
    public ProfileView create(ProfileInput input, String operator) {
        DigitalHumanProfileEntity entity = new DigitalHumanProfileEntity();
        apply(entity, input);
        boolean first = profiles.count() == 0;
        entity.setDefaultProfile(first || profiles.findAllByDefaultProfileTrue().isEmpty());
        entity.setCreatedBy(normalizeOperator(operator));
        entity.setUpdatedBy(normalizeOperator(operator));
        Instant now = Instant.now();
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        return view(profiles.save(entity));
    }

    @Transactional
    public ProfileView update(Long id, ProfileInput input, String operator) {
        DigitalHumanProfileEntity entity = find(id);
        apply(entity, input);
        entity.setUpdatedBy(normalizeOperator(operator));
        entity.setUpdatedAt(Instant.now());
        return view(profiles.save(entity));
    }

    @Transactional
    public void delete(Long id) {
        DigitalHumanProfileEntity entity = find(id);
        boolean wasDefault = Boolean.TRUE.equals(entity.getDefaultProfile());
        profiles.delete(entity);
        if (wasDefault) {
            profiles.findAllByDefaultProfileTrue().forEach(other -> {
                other.setDefaultProfile(false);
                profiles.save(other);
            });
            profiles.findAllByOrderBySortOrderAscIdAsc().stream()
                    .filter(item -> Boolean.TRUE.equals(item.getEnabled()))
                    .findFirst()
                    .ifPresent(next -> {
                        next.setDefaultProfile(true);
                        next.setUpdatedAt(Instant.now());
                        profiles.save(next);
                    });
        }
    }

    @Transactional
    public ProfileView setDefault(Long id, String operator) {
        DigitalHumanProfileEntity target = find(id);
        validateProfileCompatibility(
                target.getAvatarId(), target.getModelType(), target.getTtsProvider(), target.getVoiceId());
        for (DigitalHumanProfileEntity item : profiles.findAllByDefaultProfileTrue()) {
            if (!item.getId().equals(id)) {
                item.setDefaultProfile(false);
                item.setUpdatedAt(Instant.now());
                item.setUpdatedBy(normalizeOperator(operator));
                profiles.save(item);
            }
        }
        target.setDefaultProfile(true);
        target.setEnabled(true);
        target.setUpdatedAt(Instant.now());
        target.setUpdatedBy(normalizeOperator(operator));
        return view(profiles.save(target));
    }

    public ActiveProfile active() {
        List<OpenTalkingClient.AvatarItem> loadedAvatars;
        try {
            loadedAvatars = openTalking.listAvatars();
        } catch (RuntimeException error) {
            loadedAvatars = List.of();
        }
        final List<OpenTalkingClient.AvatarItem> avatars = loadedAvatars;
        List<DigitalHumanProfileEntity> ordered = profiles.findAllByOrderBySortOrderAscIdAsc();
        DigitalHumanProfileEntity entity =
                ordered.stream()
                        .filter(item -> Boolean.TRUE.equals(item.getDefaultProfile()))
                        .filter(item -> isProfileCompatible(item, avatars))
                        .findFirst()
                        .orElseGet(
                                () ->
                                        ordered.stream()
                                                .filter(item -> isProfileCompatible(item, avatars))
                                                .findFirst()
                                                .orElse(null));
        if (entity == null) {
            return new ActiveProfile(
                    0L,
                    "肥鱼数字人",
                    resolveAvatarName("companion", "肥鱼数字人", avatars),
                    "companion",
                    "quicktalk",
                    "edge",
                    "zh-CN-XiaoxiaoNeural",
                    "晓晓",
                    0,
                    0,
                    0,
                    null);
        }
        return new ActiveProfile(
                entity.getId(),
                entity.getName(),
                resolveAvatarName(entity.getAvatarId(), entity.getName(), avatars),
                entity.getAvatarId(),
                entity.getModelType(),
                entity.getTtsProvider(),
                entity.getVoiceId(),
                entity.getVoiceName(),
                entity.getVoiceRate(),
                entity.getVoicePitch(),
                entity.getVoiceVolume(),
                entity.getExtraConfig());
    }

    /** 读取 OpenTalking 资产库中的形象名称；服务暂不可用时回退为配置名称。 */
    private String resolveAvatarName(
            String avatarId, String fallback, List<OpenTalkingClient.AvatarItem> avatars) {
        return avatars.stream()
                .filter(item -> avatarId.equals(item.avatarId()))
                .map(OpenTalkingClient.AvatarItem::name)
                .filter(name -> name != null && !name.isBlank())
                .findFirst()
                .orElse(fallback);
    }

    public void ensureAvatarUnused(String avatarId) {
        List<DigitalHumanProfileEntity> linked = profiles.findAllByAvatarId(avatarId);
        if (!linked.isEmpty()) {
            String names = linked.stream().map(DigitalHumanProfileEntity::getName).reduce((a, b) -> a + "、" + b).orElse("");
            throw new DigitalHumanException(
                    HttpStatus.CONFLICT, "该形象正在被数字人配置使用（" + names + "），请先切换配置");
        }
    }

    public static boolean validIdentifier(String value) {
        return value != null && IDENTIFIER.matcher(value.trim()).matches();
    }

    public static java.util.Set<String> supportedModelTypes() {
        return MODEL_TYPES;
    }

    public static boolean supportsTtsProvider(String value) {
        return value != null && TTS_PROVIDERS.contains(value.trim().toLowerCase(Locale.ROOT));
    }

    private DigitalHumanProfileEntity find(Long id) {
        return profiles.findById(id)
                .orElseThrow(() -> new DigitalHumanException(HttpStatus.NOT_FOUND, "数字人配置不存在"));
    }

    private boolean isProfileCompatible(
            DigitalHumanProfileEntity entity, List<OpenTalkingClient.AvatarItem> avatars) {
        if (entity == null || !Boolean.TRUE.equals(entity.getEnabled())) return false;
        String provider =
                entity.getTtsProvider() == null
                        ? ""
                        : entity.getTtsProvider().trim().toLowerCase(Locale.ROOT);
        String voiceId = entity.getVoiceId() == null ? "" : entity.getVoiceId().trim();
        if (voiceId.isEmpty()) return false;
        if ("edge".equals(provider) && !OPEN_TALKING_EDGE_VOICE.matcher(voiceId).matches()) return false;
        String modelType =
                entity.getModelType() == null
                        ? ""
                        : entity.getModelType().trim().toLowerCase(Locale.ROOT);
        if ("quicktalk".equals(modelType) && !avatars.isEmpty()) {
            String avatarId = entity.getAvatarId() == null ? "" : entity.getAvatarId().trim();
            return avatars.stream()
                    .anyMatch(item -> avatarId.equals(item.avatarId()) && item.hasPreviewVideo());
        }
        return true;
    }

    /**
     * 保存或设为默认前校验 OpenTalking 的实际能力：
     * QuickTalk 需要带视频模板的形象，Edge TTS 需要合法的 Edge Neural 音色。
     */
    private void validateProfileCompatibility(
            String avatarId, String modelType, String ttsProvider, String voiceId) {
        String normalizedProvider = ttsProvider == null ? "" : ttsProvider.trim().toLowerCase(Locale.ROOT);
        String normalizedVoice = voiceId == null ? "" : voiceId.trim();
        if ("edge".equals(normalizedProvider) && !OPEN_TALKING_EDGE_VOICE.matcher(normalizedVoice).matches()) {
            throw new DigitalHumanException(
                    HttpStatus.BAD_REQUEST, "Edge TTS 仅支持 Edge Neural 音色，请从音色列表重新选择");
        }
        String normalizedModel = modelType == null ? "" : modelType.trim().toLowerCase(Locale.ROOT);
        if (!"quicktalk".equals(normalizedModel)) return;
        List<OpenTalkingClient.AvatarItem> avatars = openTalking.listAvatars();
        OpenTalkingClient.AvatarItem avatar =
                avatars.stream().filter(item -> item.avatarId().equals(avatarId)).findFirst().orElse(null);
        if (avatar == null) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "数字人形象不存在或尚未生成：" + avatarId);
        }
        if (!avatar.hasPreviewVideo()) {
            String label = avatar.name() == null || avatar.name().isBlank() ? avatarId : avatar.name();
            throw new DigitalHumanException(
                    HttpStatus.BAD_REQUEST,
                    "形象“" + label + "”只有静态图片，QuickTalk 需要带视频模板的形象；请选择带视频预览的形象或先上传人物视频定制");
        }
    }

    private void apply(DigitalHumanProfileEntity entity, ProfileInput input) {
        if (input == null) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "数字人配置不能为空");
        }
        entity.setName(required(input.name(), "数字人名称不能为空", 100));
        entity.setDescription(optional(input.description(), 500));
        String avatarId = required(input.avatarId(), "请选择数字人形象", 128);
        if (!validIdentifier(avatarId)) {
            throw new DigitalHumanException(
                    HttpStatus.BAD_REQUEST, "形象标识只能包含字母、数字、下划线、连字符和点，长度 2-64 位");
        }
        entity.setAvatarId(avatarId);
        String modelType =
                normalizeChoice(input.modelType(), MODEL_TYPES, "quicktalk", "不支持的数字人模型");
        String ttsProvider =
                normalizeChoice(input.ttsProvider(), TTS_PROVIDERS, "edge", "不支持的 TTS 引擎");
        String voiceId = required(input.voiceId(), "请选择或填写音色 ID", 128);
        validateProfileCompatibility(avatarId, modelType, ttsProvider, voiceId);
        entity.setModelType(modelType);
        entity.setTtsProvider(ttsProvider);
        entity.setVoiceId(voiceId);
        entity.setVoiceName(optional(input.voiceName(), 100));
        entity.setVoiceRate(clamp(input.voiceRate(), -100, 200, 0));
        entity.setVoicePitch(clamp(input.voicePitch(), -200, 200, 0));
        entity.setVoiceVolume(clamp(input.voiceVolume(), -100, 100, 0));
        entity.setExtraConfig(normalizeExtraConfig(input.extraConfig()));
        entity.setEnabled(input.enabled() == null || input.enabled());
        entity.setSortOrder(input.sortOrder() == null ? 0 : Math.max(0, Math.min(9999, input.sortOrder())));
    }

    private ProfileView view(DigitalHumanProfileEntity entity) {
        return new ProfileView(
                entity.getId(),
                entity.getName(),
                entity.getDescription(),
                entity.getAvatarId(),
                entity.getModelType(),
                entity.getTtsProvider(),
                entity.getVoiceId(),
                entity.getVoiceName(),
                entity.getVoiceRate(),
                entity.getVoicePitch(),
                entity.getVoiceVolume(),
                entity.getExtraConfig(),
                entity.getEnabled(),
                entity.getDefaultProfile(),
                entity.getSortOrder(),
                entity.getCreatedBy(),
                entity.getUpdatedBy(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    private String normalizeChoice(String value, Set<String> allowed, String fallback, String error) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) normalized = fallback;
        if (!allowed.contains(normalized)) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, error + "：" + normalized);
        }
        return normalized;
    }

    private String normalizeExtraConfig(String value) {
        String raw = value == null ? "" : value.trim();
        if (raw.isEmpty() || "{}".equals(raw)) return null;
        if (raw.length() > 4000) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "扩展配置不能超过 4000 个字符");
        }
        try {
            JsonNode node = objectMapper.readTree(raw);
            if (node == null || !node.isObject()) {
                throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "扩展配置必须是 JSON 对象");
            }
            return objectMapper.writeValueAsString(node);
        } catch (JsonProcessingException error) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "扩展配置不是有效的 JSON");
        }
    }

    private String required(String value, String message, int maxLength) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) throw new DigitalHumanException(HttpStatus.BAD_REQUEST, message);
        if (text.length() > maxLength) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, message + "（长度不能超过 " + maxLength + "）");
        }
        return text;
    }

    private String optional(String value, int maxLength) {
        String text = value == null ? "" : value.trim();
        if (text.length() > maxLength) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "字段长度不能超过 " + maxLength);
        }
        return text.isEmpty() ? null : text;
    }

    private int clamp(Integer value, int minimum, int maximum, int fallback) {
        if (value == null) return fallback;
        return Math.max(minimum, Math.min(maximum, value));
    }

    private String normalizeOperator(String value) {
        String text = value == null ? "" : value.trim();
        return text.isEmpty() ? "system" : text;
    }
}
