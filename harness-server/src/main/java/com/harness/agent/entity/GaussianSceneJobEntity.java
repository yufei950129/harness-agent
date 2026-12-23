package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** 单视频自动生成 3DGS 场景的一次异步任务。 */
@Entity
@Table(
        name = "t_gaussian_scene_jobs",
        indexes = {
            @Index(name = "idx_gaussian_job_status_created", columnList = "status,created_at"),
            @Index(name = "idx_gaussian_job_created_by", columnList = "created_by,created_at")
        })
public class GaussianSceneJobEntity {
    public static final String STATUS_QUEUED = "QUEUED";
    public static final String STATUS_RUNNING = "RUNNING";
    public static final String STATUS_SUCCEEDED = "SUCCEEDED";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_CANCELED = "CANCELED";

    @Id
    @Column(length = 36)
    private String id;
    @Column(nullable = false, length = 120)
    private String name;
    @Column(length = 1000)
    private String description;
    @Column(name = "video_object_key", nullable = false, length = 1024)
    private String videoObjectKey;
    @Column(name = "video_file_name", nullable = false, length = 255)
    private String videoFileName;
    @Column(name = "video_content_type", nullable = false, length = 128)
    private String videoContentType;
    @Column(name = "video_size_bytes", nullable = false)
    private long videoSizeBytes;
    @Column(nullable = false, length = 16)
    private String status = STATUS_QUEUED;
    @Column(length = 32)
    private String stage = "queued";
    @Column(nullable = false)
    private Integer progress = 0;
    @Column(length = 1000)
    private String message;
    @Column(name = "error_message", length = 4000)
    private String errorMessage;
    @Column(name = "scene_id", length = 36)
    private String sceneId;
    @Column(name = "agent_id")
    private Long agentId;
    @Column(name = "digital_human_profile_id")
    private Long digitalHumanProfileId;
    @Column(name = "camera_config", length = 4000)
    private String cameraConfig;
    @Column(nullable = false)
    private Boolean enabled = true;
    @Column(nullable = false)
    private Integer sortOrder = 0;
    @Column(name = "created_by", nullable = false, length = 64)
    private String createdBy;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "started_at")
    private Instant startedAt;
    @Column(name = "finished_at")
    private Instant finishedAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getVideoObjectKey() { return videoObjectKey; }
    public void setVideoObjectKey(String value) { this.videoObjectKey = value; }
    public String getVideoFileName() { return videoFileName; }
    public void setVideoFileName(String value) { this.videoFileName = value; }
    public String getVideoContentType() { return videoContentType; }
    public void setVideoContentType(String value) { this.videoContentType = value; }
    public long getVideoSizeBytes() { return videoSizeBytes; }
    public void setVideoSizeBytes(long value) { this.videoSizeBytes = value; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getStage() { return stage; }
    public void setStage(String stage) { this.stage = stage; }
    public Integer getProgress() { return progress; }
    public void setProgress(Integer progress) { this.progress = progress; }
    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public String getSceneId() { return sceneId; }
    public void setSceneId(String sceneId) { this.sceneId = sceneId; }
    public Long getAgentId() { return agentId; }
    public void setAgentId(Long agentId) { this.agentId = agentId; }
    public Long getDigitalHumanProfileId() { return digitalHumanProfileId; }
    public void setDigitalHumanProfileId(Long value) { this.digitalHumanProfileId = value; }
    public String getCameraConfig() { return cameraConfig; }
    public void setCameraConfig(String cameraConfig) { this.cameraConfig = cameraConfig; }
    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getStartedAt() { return startedAt; }
    public void setStartedAt(Instant startedAt) { this.startedAt = startedAt; }
    public Instant getFinishedAt() { return finishedAt; }
    public void setFinishedAt(Instant finishedAt) { this.finishedAt = finishedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
