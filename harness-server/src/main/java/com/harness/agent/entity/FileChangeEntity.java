package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** PostgreSQL 文件变更记录。 */
@Entity
@Table(
        name = "t_file_changes",
        indexes = {
            @Index(name = "idx_file_changes_session", columnList = "namespace,sessionId"),
            @Index(name = "idx_file_changes_session_seq", columnList = "namespace,sessionId,seq"),
            @Index(name = "idx_file_changes_artifact", columnList = "namespace,sessionId,artifactId")
        })
public class FileChangeEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 命名空间，通常为用户名。 */
    @Column(nullable = false, length = 190)
    private String namespace;

    /** 会话 ID。 */
    @Column(nullable = false, length = 190)
    private String sessionId;

    /** 会话内变更序号。 */
    @Column(nullable = false)
    private long seq;

    /** 变更时间戳（毫秒）。 */
    @Column(nullable = false)
    private long timestamp;

    /** 工作区相对路径。 */
    @Column(nullable = false, length = 1024)
    private String path;

    /** 统一 diff 文本。 */
    @Column(columnDefinition = "text")
    private String diff;

    /** 新增行数。 */
    @Column(nullable = false)
    private int added;

    /** 删除行数。 */
    @Column(nullable = false)
    private int removed;

    /** 产物 ID，产物类变更才有值。 */
    @Column(length = 64)
    private String artifactId;

    /** MinIO 对象键。 */
    @Column(length = 1024)
    private String objectKey;

    /** 产物大小（字节）。 */
    @Column
    private Long sizeBytes;

    /** 产物内容 SHA-256。 */
    @Column(length = 64)
    private String sha256;

    /** 记录创建时间。 */
    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回命名空间。 */
    public String getNamespace() {
        return namespace;
    }

    /** 设置命名空间。 */
    public void setNamespace(String namespace) {
        this.namespace = namespace;
    }

    /** 返回会话 ID。 */
    public String getSessionId() {
        return sessionId;
    }

    /** 设置会话 ID。 */
    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    /** 返回变更序号。 */
    public long getSeq() {
        return seq;
    }

    /** 设置变更序号。 */
    public void setSeq(long seq) {
        this.seq = seq;
    }

    /** 返回变更时间戳。 */
    public long getTimestamp() {
        return timestamp;
    }

    /** 设置变更时间戳。 */
    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    /** 返回工作区相对路径。 */
    public String getPath() {
        return path;
    }

    /** 设置工作区相对路径。 */
    public void setPath(String path) {
        this.path = path;
    }

    /** 返回 diff 文本。 */
    public String getDiff() {
        return diff;
    }

    /** 设置 diff 文本。 */
    public void setDiff(String diff) {
        this.diff = diff;
    }

    /** 返回新增行数。 */
    public int getAdded() {
        return added;
    }

    /** 设置新增行数。 */
    public void setAdded(int added) {
        this.added = added;
    }

    /** 返回删除行数。 */
    public int getRemoved() {
        return removed;
    }

    /** 设置删除行数。 */
    public void setRemoved(int removed) {
        this.removed = removed;
    }

    /** 返回产物 ID。 */
    public String getArtifactId() {
        return artifactId;
    }

    /** 设置产物 ID。 */
    public void setArtifactId(String artifactId) {
        this.artifactId = artifactId;
    }

    /** 返回 MinIO 对象键。 */
    public String getObjectKey() {
        return objectKey;
    }

    /** 设置 MinIO 对象键。 */
    public void setObjectKey(String objectKey) {
        this.objectKey = objectKey;
    }

    /** 返回产物大小。 */
    public Long getSizeBytes() {
        return sizeBytes;
    }

    /** 设置产物大小。 */
    public void setSizeBytes(Long sizeBytes) {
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

    /** 返回创建时间。 */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** 设置创建时间。 */
    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
