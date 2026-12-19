package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** 知识库中的一份原始文档及其解析状态。 */
@Entity
@Table(
        name = "t_kb_document",
        indexes = {
            @Index(name = "idx_kb_document_kb", columnList = "knowledge_base_id"),
            @Index(name = "idx_kb_document_status", columnList = "status")
        })
public class KnowledgeDocumentEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 所属知识库 ID。 */
    @Column(name = "knowledge_base_id", nullable = false)
    private Long knowledgeBaseId;

    /** 上传人用户名。 */
    @Column(name = "owner_name", nullable = false, length = 128)
    private String ownerName;

    /** 文档文件名。 */
    @Column(nullable = false, length = 255)
    private String name;

    /** MinIO 对象键。 */
    @Column(name = "object_key", nullable = false, length = 512)
    private String objectKey;

    /** MIME 类型。 */
    @Column(name = "mime_type", length = 150)
    private String mimeType;

    /** 文件大小（字节）。 */
    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    /** 文件内容 SHA-256。 */
    @Column(length = 64)
    private String sha256;

    /** 解析状态。 */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private DocumentStatus status;

    /** 已入库分块数量。 */
    @Column(name = "chunk_count", nullable = false)
    private int chunkCount;

    /** 是否启用检索。 */
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean enabled = true;

    /** 解析失败原因。 */
    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    /** 创建时间。 */
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** 更新时间。 */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** 解析开始时间。 */
    @Column(name = "started_at")
    private Instant startedAt;

    /** 解析完成时间。 */
    @Column(name = "completed_at")
    private Instant completedAt;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 设置主键。 */
    public void setId(Long id) {
        this.id = id;
    }

    /** 返回所属知识库 ID。 */
    public Long getKnowledgeBaseId() {
        return knowledgeBaseId;
    }

    /** 设置所属知识库 ID。 */
    public void setKnowledgeBaseId(Long knowledgeBaseId) {
        this.knowledgeBaseId = knowledgeBaseId;
    }

    /** 返回上传人用户名。 */
    public String getOwnerName() {
        return ownerName;
    }

    /** 设置上传人用户名。 */
    public void setOwnerName(String ownerName) {
        this.ownerName = ownerName;
    }

    /** 返回文档文件名。 */
    public String getName() {
        return name;
    }

    /** 设置文档文件名。 */
    public void setName(String name) {
        this.name = name;
    }

    /** 返回 MinIO 对象键。 */
    public String getObjectKey() {
        return objectKey;
    }

    /** 设置 MinIO 对象键。 */
    public void setObjectKey(String objectKey) {
        this.objectKey = objectKey;
    }

    /** 返回 MIME 类型。 */
    public String getMimeType() {
        return mimeType;
    }

    /** 设置 MIME 类型。 */
    public void setMimeType(String mimeType) {
        this.mimeType = mimeType;
    }

    /** 返回文件大小。 */
    public long getSizeBytes() {
        return sizeBytes;
    }

    /** 设置文件大小。 */
    public void setSizeBytes(long sizeBytes) {
        this.sizeBytes = sizeBytes;
    }

    /** 返回内容 SHA-256。 */
    public String getSha256() {
        return sha256;
    }

    /** 设置内容 SHA-256。 */
    public void setSha256(String sha256) {
        this.sha256 = sha256;
    }

    /** 返回解析状态。 */
    public DocumentStatus getStatus() {
        return status;
    }

    /** 设置解析状态。 */
    public void setStatus(DocumentStatus status) {
        this.status = status;
    }

    /** 返回分块数量。 */
    public int getChunkCount() {
        return chunkCount;
    }

    /** 设置分块数量。 */
    public void setChunkCount(int chunkCount) {
        this.chunkCount = chunkCount;
    }

    /** 返回是否启用检索。 */
    public boolean isEnabled() {
        return enabled;
    }

    /** 设置是否启用检索。 */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** 返回解析失败原因。 */
    public String getErrorMessage() {
        return errorMessage;
    }

    /** 设置解析失败原因。 */
    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    /** 返回创建时间。 */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** 设置创建时间。 */
    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    /** 返回更新时间。 */
    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** 设置更新时间。 */
    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    /** 返回解析开始时间。 */
    public Instant getStartedAt() {
        return startedAt;
    }

    /** 设置解析开始时间。 */
    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    /** 返回解析完成时间。 */
    public Instant getCompletedAt() {
        return completedAt;
    }

    /** 设置解析完成时间。 */
    public void setCompletedAt(Instant completedAt) {
        this.completedAt = completedAt;
    }
}
