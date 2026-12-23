package com.harness.agent.controller;

import com.harness.agent.digitalhuman.DigitalHumanException;
import com.harness.agent.digitalhuman.DigitalHumanService;
import com.harness.agent.digitalhuman.OpenTalkingClient;
import com.harness.agent.digitalhuman.OpenTalkingClient.AvatarCreateResult;
import com.harness.agent.digitalhuman.OpenTalkingClient.AvatarItem;
import com.harness.agent.digitalhuman.OpenTalkingClient.RuntimeStatus;
import com.harness.agent.digitalhuman.OpenTalkingClient.VoiceCatalog;
import com.harness.agent.digitalhuman.OpenTalkingClient.VoiceCloneResult;
import com.harness.agent.digitalhuman.OpenTalkingClient.VoicePreset;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 运维管理中的数字人配置、形象生成与声音试听接口。 */
@RestController
@RequestMapping("/api/system/digital-humans")
public class DigitalHumanAdminController {

    private static final Set<String> VIDEO_EXTENSIONS =
            Set.of("mp4", "mov", "avi", "mkv", "webm", "m4v");

    private final DigitalHumanService service;
    private final OpenTalkingClient openTalking;

    public DigitalHumanAdminController(DigitalHumanService service, OpenTalkingClient openTalking) {
        this.service = service;
        this.openTalking = openTalking;
    }

    public record AvatarUpdateInput(String personMode) {}

    public record VoicePreviewInput(
            String voiceId, String text, String ttsProvider) {}

    @GetMapping("/profiles")
    @PreAuthorize("@ss.hasPermi('system:digital-human:list')")
    public List<DigitalHumanService.ProfileView> profiles() {
        return service.list();
    }

    @PostMapping("/profiles")
    @PreAuthorize("@ss.hasPermi('system:digital-human:add')")
    public DigitalHumanService.ProfileView createProfile(
            @RequestBody(required = false) DigitalHumanService.ProfileInput input,
            Authentication authentication) {
        return service.create(input, operator(authentication));
    }

    @PutMapping("/profiles/{id}")
    @PreAuthorize("@ss.hasPermi('system:digital-human:edit')")
    public DigitalHumanService.ProfileView updateProfile(
            @PathVariable Long id,
            @RequestBody(required = false) DigitalHumanService.ProfileInput input,
            Authentication authentication) {
        return service.update(id, input, operator(authentication));
    }

    @DeleteMapping("/profiles/{id}")
    @PreAuthorize("@ss.hasPermi('system:digital-human:remove')")
    public void deleteProfile(@PathVariable Long id) {
        service.delete(id);
    }

    @PutMapping("/profiles/{id}/default")
    @PreAuthorize("@ss.hasPermi('system:digital-human:default')")
    public DigitalHumanService.ProfileView setDefault(
            @PathVariable Long id, Authentication authentication) {
        return service.setDefault(id, operator(authentication));
    }

    @GetMapping("/status")
    @PreAuthorize("@ss.hasPermi('system:digital-human:list')")
    public RuntimeStatus status() {
        return openTalking.status();
    }

    @GetMapping("/voices")
    @PreAuthorize("@ss.hasPermi('system:digital-human:list')")
    public VoiceCatalog voices() {
        try {
            return openTalking.voices();
        } catch (DigitalHumanException error) {
            return fallbackVoices();
        }
    }

    @PostMapping(value = "/voices/preview")
    @PreAuthorize("@ss.hasPermi('system:digital-human:voice:preview')")
    public ResponseEntity<byte[]> previewVoice(
            @RequestBody(required = false) VoicePreviewInput input) {
        if (input == null || input.voiceId() == null || input.voiceId().isBlank()) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "请先选择或填写音色 ID");
        }
        String text = input.text() == null ? "" : input.text().trim();
        if (text.isEmpty()) text = "你好，我是肥鱼数字人，这是当前音色的试听效果。";
        if (text.length() > 500) text = text.substring(0, 500);
        OpenTalkingClient.PreviewAudio audio =
                openTalking.previewVoice(
                        input.ttsProvider() == null || input.ttsProvider().isBlank()
                                ? "edge"
                                : input.ttsProvider().trim(),
                        input.voiceId().trim(),
                        text);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(audio.contentType()))
                .cacheControl(CacheControl.noStore())
                .body(audio.body());
    }

    @PostMapping(value = "/voices/clone", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@ss.hasPermi('system:digital-human:voice:clone')")
    public VoiceCloneResult cloneVoice(
            @RequestPart("audio") MultipartFile audio,
            @RequestParam("provider") String provider,
            @RequestParam("targetModel") String targetModel,
            @RequestParam("displayLabel") String displayLabel,
            @RequestParam(value = "promptText", required = false) String promptText) {
        String normalizedProvider = provider == null ? "" : provider.trim().toLowerCase(Locale.ROOT);
        if (!DigitalHumanService.supportsTtsProvider(normalizedProvider)) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "不支持的 OpenTalking 声音克隆引擎");
        }
        String model = targetModel == null ? "" : targetModel.trim();
        String label = displayLabel == null ? "" : displayLabel.trim();
        if (label.isEmpty() || label.length() > 100) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "音色名称不能为空且不能超过 100 个字符");
        }
        if (model.isEmpty() || model.length() > 160) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "请填写克隆目标模型");
        }
        return openTalking.cloneVoice(audio, normalizedProvider, model, label, promptText);
    }

    @GetMapping("/avatars")
    @PreAuthorize("@ss.hasPermi('system:digital-human:list')")
    public List<AvatarItem> avatars() {
        return openTalking.listAvatars();
    }

    @PostMapping(value = "/avatars", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@ss.hasPermi('system:digital-human:avatar:add')")
    public AvatarCreateResult createAvatar(
            @RequestPart("videoFile") MultipartFile videoFile,
            @RequestParam("name") String name,
            @RequestParam(value = "baseAvatarId", required = false) String baseAvatarId,
            @RequestParam(value = "modelType", defaultValue = "quicktalk") String modelType,
            @RequestParam(value = "personMode", defaultValue = "single") String personMode,
            @RequestParam(value = "removeBackground", defaultValue = "false") Boolean removeBackground) {
        String normalizedName = name == null ? "" : name.trim();
        if (normalizedName.isEmpty() || normalizedName.length() > 100) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "形象名称不能为空且不能超过 100 个字符");
        }
        String normalizedModel = modelType == null ? "quicktalk" : modelType.trim().toLowerCase(Locale.ROOT);
        if (!DigitalHumanService.supportedModelTypes().contains(normalizedModel)) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "不支持的数字人模型");
        }
        String normalizedPersonMode =
                "double".equalsIgnoreCase(personMode == null ? "" : personMode.trim()) ? "double" : "single";
        if (baseAvatarId != null && !baseAvatarId.isBlank() && !DigitalHumanService.validIdentifier(baseAvatarId.trim())) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "基础形象标识不合法");
        }
        String filename = videoFile == null || videoFile.getOriginalFilename() == null ? "" : videoFile.getOriginalFilename();
        int dot = filename.lastIndexOf('.');
        String extension = dot >= 0 ? filename.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
        if (!VIDEO_EXTENSIONS.contains(extension)) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "请上传 mp4、mov、avi、mkv 或 webm 视频文件");
        }
        return openTalking.createAvatar(
                videoFile,
                baseAvatarId == null ? "" : baseAvatarId.trim(),
                normalizedName,
                normalizedModel,
                normalizedPersonMode,
                Boolean.TRUE.equals(removeBackground));
    }

    @PutMapping("/avatars/{avatarId}")
    @PreAuthorize("@ss.hasPermi('system:digital-human:avatar:edit')")
    public void updateAvatar(
            @PathVariable String avatarId, @RequestBody(required = false) AvatarUpdateInput input) {
        String personMode = input == null || input.personMode() == null ? "single" : input.personMode().trim();
        if (!Set.of("single", "double").contains(personMode)) {
            throw new DigitalHumanException(HttpStatus.BAD_REQUEST, "形象模式仅支持单人 single 或双人 double");
        }
        openTalking.updateAvatarPersonMode(avatarId, personMode);
    }

    @DeleteMapping("/avatars/{avatarId}")
    @PreAuthorize("@ss.hasPermi('system:digital-human:avatar:remove')")
    public void deleteAvatar(@PathVariable String avatarId) {
        service.ensureAvatarUnused(avatarId);
        openTalking.deleteAvatar(avatarId);
    }

    @GetMapping("/avatars/{avatarId}/thumbnail")
    @PreAuthorize("@ss.hasPermi('system:digital-human:list')")
    public ResponseEntity<byte[]> thumbnail(@PathVariable String avatarId) {
        byte[] bytes = openTalking.avatarThumbnail(avatarId);
        MediaType contentType =
                bytes.length >= 4
                                && (bytes[0] & 0xFF) == 0x89
                                && bytes[1] == 0x50
                                && bytes[2] == 0x4E
                                && bytes[3] == 0x47
                        ? MediaType.IMAGE_PNG
                        : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok()
                .contentType(contentType)
                .cacheControl(CacheControl.noStore())
                .body(bytes);
    }

    private VoiceCatalog fallbackVoices() {
        return new VoiceCatalog(
                "edge",
                "zh-CN-XiaoxiaoNeural",
                List.of(
                        new VoicePreset(
                                "zh-CN-XiaoxiaoNeural", "晓晓", "女", "普通话", "温柔自然，适合日常陪伴与对话", List.of("推荐"), "edge"),
                        new VoicePreset(
                                "zh-CN-XiaoyiNeural", "晓伊", "女", "普通话", "活泼亲切，适合客服与讲解", List.of("活泼"), "edge"),
                        new VoicePreset(
                                "zh-CN-YunxiNeural", "云希", "男", "普通话", "阳光清朗，适合年轻助手", List.of("阳光"), "edge"),
                        new VoicePreset(
                                "zh-CN-YunxiaNeural", "云夏", "男", "普通话", "少年清澈，适合活力型数字人", List.of("默认"), "edge"),
                        new VoicePreset(
                                "zh-CN-YunyangNeural", "云扬", "男", "普通话", "专业沉稳，适合新闻与商务播报", List.of("专业"), "edge"),
                        new VoicePreset(
                                "zh-CN-YunjianNeural", "云健", "男", "普通话", "激昂有力，适合解说与演讲", List.of("解说"), "edge")),
                false,
                false,
                false,
                false);
    }

    private String operator(Authentication authentication) {
        return authentication == null ? "system" : authentication.getName();
    }

}
