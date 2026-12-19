package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** 用户上传附件元数据；文件本体保存在 MinIO。 */
@Entity
@Table(
        name = "t_chat_attachments",
        indexes = {
            @Index(name = "idx_chat_attachment_session", columnList = "username,sessionId"),
            @Index(name = "idx_chat_attachment_id", columnList = "attachmentId", unique = true)
        })
public class ChatAttachmentEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 对外使用的稳定附件 ID。 */
    @Column(nullable = false, unique = true, length = 64)
    private String attachmentId;

    /** 上传用户名。 */
    @Column(nullable = false, length = 190)
    private String username;

    /** 所属会话 ID。 */
    @Column(nullable = false, length = 190)
    private String sessionId;

    /** 原始文件名。 */
    @Column(nullable = false, length = 512)
    private String originalName;

    /** 工作区相对路径。 */
    @Column(nullable = false, length = 1024)
    private String relativePath;

    /** MinIO 对象键。 */
    @Column(nullable = false, length = 1024)
    private String objectKey;

    /** MIME 类型。 */
    @Column(nullable = false, length = 255)
    private String mimeType;

    /** 文件大小（字节）。 */
    @Column(nullable = false)
    private long sizeBytes;

    /** 文件内容 SHA-256。 */
    @Column(length = 64)
    private String sha256;

    /** 上传时间。 */
    @Column(nullable = false)
    private Instant createdAt;

    /** 返回主键。 */
    public Long getId() { return id; }
    /** 返回附件 ID。 */
    public String getAttachmentId() { return attachmentId; }
    /** 设置附件 ID。 */
    public void setAttachmentId(String attachmentId) { this.attachmentId = attachmentId; }
    /** 返回上传用户名。 */
    public String getUsername() { return username; }
    /** 设置上传用户名。 */
    public void setUsername(String username) { this.username = username; }
    /** 返回所属会话 ID。 */
    public String getSessionId() { return sessionId; }
    /** 设置所属会话 ID。 */
    public void setSessionId(String sessionId) { this.sessionId = sessionId; }
    /** 返回原始文件名。 */
    public String getOriginalName() { return originalName; }
    /** 设置原始文件名。 */
    public void setOriginalName(String originalName) { this.originalName = originalName; }
    /** 返回工作区相对路径。 */
    public String getRelativePath() { return relativePath; }
    /** 设置工作区相对路径。 */
    public void setRelativePath(String relativePath) { this.relativePath = relativePath; }
    /** 返回 MinIO 对象键。 */
    public String getObjectKey() { return objectKey; }
    /** 设置 MinIO 对象键。 */
    public void setObjectKey(String objectKey) { this.objectKey = objectKey; }
    /** 返回 MIME 类型。 */
    public String getMimeType() { return mimeType; }
    /** 设置 MIME 类型。 */
    public void setMimeType(String mimeType) { this.mimeType = mimeType; }
    /** 返回文件大小。 */
    public long getSizeBytes() { return sizeBytes; }
    /** 设置文件大小。 */
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }
    /** 返回内容 SHA-256。 */
    public String getSha256() { return sha256; }
    /** 设置内容 SHA-256。 */
    public void setSha256(String sha256) { this.sha256 = sha256; }
    /** 返回上传时间。 */
    public Instant getCreatedAt() { return createdAt; }
    /** 设置上传时间。 */
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
