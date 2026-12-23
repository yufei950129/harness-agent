package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** 3D 高斯泼溅实景场景：资源保存在 MinIO，数据库只记录元数据与发布状态。 */
@Entity
@Table(
        name = "t_gaussian_scenes",
        indexes = {
            @Index(name = "idx_gaussian_scene_status", columnList = "status,enabled,sort_order"),
            @Index(name = "idx_gaussian_scene_updated", columnList = "updated_at")
        })
public class GaussianSceneEntity {

    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_PUBLISHED = "PUBLISHED";

    @Id
    @Column(length = 36)
    private String id;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 1000)
    private String description;

    @Column(name = "object_key", nullable = false, unique = true, length = 1024)
    private String objectKey;

    @Column(name = "asset_file_name", nullable = false, length = 255)
    private String assetFileName;

    @Column(name = "asset_format", nullable = false, length = 16)
    private String assetFormat;

    @Column(name = "asset_content_type", nullable = false, length = 255)
    private String assetContentType;

    @Column(name = "asset_size_bytes", nullable = false)
    private long assetSizeBytes;

    @Column(name = "asset_sha256", length = 64)
    private String assetSha256;

    @Column(nullable = false, length = 16)
    private String status = STATUS_DRAFT;

    @Column(nullable = false)
    private Boolean enabled = true;

    @Column(name = "agent_id")
    private Long agentId;

    @Column(name = "digital_human_profile_id")
    private Long digitalHumanProfileId;

    @Column(name = "camera_config", length = 4000)
    private String cameraConfig;

    @Column(nullable = false)
    private Integer sortOrder = 0;

    @Column(nullable = false, length = 64)
    private String createdBy;

    @Column(nullable = false, length = 64)
    private String updatedBy;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getObjectKey() { return objectKey; }
    public void setObjectKey(String objectKey) { this.objectKey = objectKey; }
    public String getAssetFileName() { return assetFileName; }
    public void setAssetFileName(String assetFileName) { this.assetFileName = assetFileName; }
    public String getAssetFormat() { return assetFormat; }
    public void setAssetFormat(String assetFormat) { this.assetFormat = assetFormat; }
    public String getAssetContentType() { return assetContentType; }
    public void setAssetContentType(String assetContentType) { this.assetContentType = assetContentType; }
    public long getAssetSizeBytes() { return assetSizeBytes; }
    public void setAssetSizeBytes(long assetSizeBytes) { this.assetSizeBytes = assetSizeBytes; }
    public String getAssetSha256() { return assetSha256; }
    public void setAssetSha256(String assetSha256) { this.assetSha256 = assetSha256; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }
    public Long getAgentId() { return agentId; }
    public void setAgentId(Long agentId) { this.agentId = agentId; }
    public Long getDigitalHumanProfileId() { return digitalHumanProfileId; }
    public void setDigitalHumanProfileId(Long digitalHumanProfileId) { this.digitalHumanProfileId = digitalHumanProfileId; }
    public String getCameraConfig() { return cameraConfig; }
    public void setCameraConfig(String cameraConfig) { this.cameraConfig = cameraConfig; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
