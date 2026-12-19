package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** PostgreSQL 会话轨迹记录。 */
@Entity
@Table(
        name = "t_trajectory_records",
        indexes = {
            @Index(name = "idx_trajectory_session", columnList = "namespace,sessionId"),
            @Index(name = "idx_trajectory_session_seq", columnList = "namespace,sessionId,seq")
        },
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_trajectory_dedupe",
                        columnNames = {"namespace", "sessionId", "dedupeKey"}))
public class TrajectoryRecordEntity {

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

    /** 会话内事件序号。 */
    @Column(nullable = false)
    private long seq;

    /** 事件时间戳（毫秒）。 */
    @Column(nullable = false)
    private long timestamp;

    /** 事件来源：user / agent / system 等。 */
    @Column(nullable = false, length = 32)
    private String source;

    /** 事件类型。 */
    @Column(nullable = false, length = 64)
    private String type;

    /** 幂等去重键。 */
    @Column(length = 255)
    private String dedupeKey;

    /** 事件数据 JSON。 */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String data = "{}";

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

    /** 返回事件序号。 */
    public long getSeq() {
        return seq;
    }

    /** 设置事件序号。 */
    public void setSeq(long seq) {
        this.seq = seq;
    }

    /** 返回事件时间戳。 */
    public long getTimestamp() {
        return timestamp;
    }

    /** 设置事件时间戳。 */
    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    /** 返回事件来源。 */
    public String getSource() {
        return source;
    }

    /** 设置事件来源。 */
    public void setSource(String source) {
        this.source = source;
    }

    /** 返回事件类型。 */
    public String getType() {
        return type;
    }

    /** 设置事件类型。 */
    public void setType(String type) {
        this.type = type;
    }

    /** 返回幂等去重键。 */
    public String getDedupeKey() {
        return dedupeKey;
    }

    /** 设置幂等去重键。 */
    public void setDedupeKey(String dedupeKey) {
        this.dedupeKey = dedupeKey;
    }

    /** 返回事件数据 JSON。 */
    public String getData() {
        return data;
    }

    /** 设置事件数据 JSON，空值回退空对象。 */
    public void setData(String data) {
        this.data = data == null || data.isBlank() ? "{}" : data;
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
