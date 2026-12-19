package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** 用户个人文档库中的一份独立文档副本。 */
@Entity
@Table(
        name = "t_my_documents",
        indexes = {
            @Index(name = "idx_my_documents_owner_updated", columnList = "owner_username,updated_at"),
            @Index(name = "idx_my_documents_owner_source", columnList = "owner_username,source_type"),
            @Index(name = "idx_my_documents_source", columnList = "owner_username,source_session_id,source_artifact_id")
        })
public class MyDocumentEntity {

    /** 文档由智能体对话产物保存而来。 */
    public static final String SOURCE_AGENT = "AGENT";
    /** 文档由用户从本地直接上传。 */
    public static final String SOURCE_LOCAL_UPLOAD = "LOCAL_UPLOAD";

    /** 对外使用的稳定文档 ID。 */
    @Id
    @Column(length = 36)
    private String id;

    /** 文档归属用户名。 */
    @Column(name = "owner_username", nullable = false, length = 190)
    private String ownerUsername;

    /** 文档显示名称。 */
    @Column(nullable = false, length = 255)
    private String name;

    /** MinIO 对象键。 */
    @Column(name = "object_key", nullable = false, unique = true, length = 1024)
    private String objectKey;

    /** MIME 类型。 */
    @Column(name = "content_type", nullable = false, length = 255)
    private String contentType;

    /** 文件大小（字节）。 */
    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    /** 文件内容 SHA-256。 */
    @Column(length = 64)
    private String sha256;

    /** 来源会话 ID；直接上传的文档可为空。 */
    @Column(name = "source_session_id", length = 190)
    private String sourceSessionId;

    /** 来源聊天产物 ID。 */
    @Column(name = "source_artifact_id", length = 64)
    private String sourceArtifactId;

    /** 文档来源：AGENT 或 LOCAL_UPLOAD；历史数据为空时按 sourceArtifactId 推断。 */
    @Column(name = "source_type", length = 32)
    private String sourceType;

    /** 创建时间。 */
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** 最后修改时间。 */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getOwnerUsername() {
        return ownerUsername;
    }

    public void setOwnerUsername(String ownerUsername) {
        this.ownerUsername = ownerUsername;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getObjectKey() {
        return objectKey;
    }

    public void setObjectKey(String objectKey) {
        this.objectKey = objectKey;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public void setSizeBytes(long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public void setSha256(String sha256) {
        this.sha256 = sha256;
    }

    public String getSourceSessionId() {
        return sourceSessionId;
    }

    public void setSourceSessionId(String sourceSessionId) {
        this.sourceSessionId = sourceSessionId;
    }

    public String getSourceArtifactId() {
        return sourceArtifactId;
    }

    public void setSourceArtifactId(String sourceArtifactId) {
        this.sourceArtifactId = sourceArtifactId;
    }

    public String getSourceType() {
        return sourceType;
    }

    public void setSourceType(String sourceType) {
        this.sourceType = sourceType;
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
