package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** 数字人配置：形象、声音参数和可扩展引擎配置。 */
@Entity
@Table(
        name = "t_digital_human_profiles",
        indexes = {
            @Index(name = "idx_digital_human_enabled", columnList = "enabled"),
            @Index(name = "idx_digital_human_default", columnList = "is_default")
        })
public class DigitalHumanProfileEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 500)
    private String description;

    /** OpenTalking 资产库中的形象标识。 */
    @Column(nullable = false, length = 128)
    private String avatarId = "companion";

    /** OpenTalking 合成模型：quicktalk / wav2lip / musetalk / flashtalk / flashhead / fasterliveportrait。 */
    @Column(nullable = false, length = 32)
    private String modelType = "quicktalk";

    /** OpenTalking TTS provider：默认使用 edge，也可选择本地 CosyVoice、IndexTTS 或云端音色。 */
    @Column(nullable = false, length = 32)
    private String ttsProvider = "edge";

    @Column(nullable = false, length = 128)
    private String voiceId = "zh-CN-XiaoxiaoNeural";

    @Column(length = 100)
    private String voiceName;

    /** 兼容字段：OpenTalking 的标准 speak/preview 接口不使用语速参数。 */
    @Column(nullable = false)
    private Integer voiceRate = 0;

    /** 兼容字段：OpenTalking 的标准 speak/preview 接口不使用音调参数。 */
    @Column(nullable = false)
    private Integer voicePitch = 0;

    /** 兼容字段：OpenTalking 的标准 speak/preview 接口不使用音量参数。 */
    @Column(nullable = false)
    private Integer voiceVolume = 0;

    /** 扩展配置 JSON，例如情感、语言、参考文本或第三方 TTS 参数。 */
    @Column(length = 4000)
    private String extraConfig;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(name = "is_default", nullable = false)
    private Boolean defaultProfile = false;

    @Column(nullable = false)
    private Integer sortOrder = 0;

    @Column(length = 64)
    private String createdBy;

    @Column(length = 64)
    private String updatedBy;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getAvatarId() {
        return avatarId;
    }

    public void setAvatarId(String avatarId) {
        this.avatarId = avatarId;
    }

    public String getModelType() {
        return modelType;
    }

    public void setModelType(String modelType) {
        this.modelType = modelType;
    }

    public String getTtsProvider() {
        return ttsProvider;
    }

    public void setTtsProvider(String ttsProvider) {
        this.ttsProvider = ttsProvider;
    }

    public String getVoiceId() {
        return voiceId;
    }

    public void setVoiceId(String voiceId) {
        this.voiceId = voiceId;
    }

    public String getVoiceName() {
        return voiceName;
    }

    public void setVoiceName(String voiceName) {
        this.voiceName = voiceName;
    }

    public Integer getVoiceRate() {
        return voiceRate;
    }

    public void setVoiceRate(Integer voiceRate) {
        this.voiceRate = voiceRate;
    }

    public Integer getVoicePitch() {
        return voicePitch;
    }

    public void setVoicePitch(Integer voicePitch) {
        this.voicePitch = voicePitch;
    }

    public Integer getVoiceVolume() {
        return voiceVolume;
    }

    public void setVoiceVolume(Integer voiceVolume) {
        this.voiceVolume = voiceVolume;
    }

    public String getExtraConfig() {
        return extraConfig;
    }

    public void setExtraConfig(String extraConfig) {
        this.extraConfig = extraConfig;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }

    public Boolean getDefaultProfile() {
        return defaultProfile;
    }

    public void setDefaultProfile(Boolean defaultProfile) {
        this.defaultProfile = defaultProfile;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
