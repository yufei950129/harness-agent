package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 可重建 Durable Agent 的不可变定义快照。 */
@Entity
@Table(name = "t_durable_agent_definition")
public class DurableDefinitionEntity {

    /** 定义版本号，主键。 */
    @Id
    @Column(nullable = false, length = 64)
    private String definitionVersion;

    /** 定义种类：主智能体或自定义智能体。 */
    @Column(nullable = false, length = 64)
    private String kind;

    /** 定义内容的规范化 JSON。 */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String canonicalJson;

    /** 创建时间。 */
    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** 返回定义版本号。 */
    public String getDefinitionVersion() {
        return definitionVersion;
    }

    /** 设置定义版本号。 */
    public void setDefinitionVersion(String definitionVersion) {
        this.definitionVersion = definitionVersion;
    }

    /** 返回定义种类。 */
    public String getKind() {
        return kind;
    }

    /** 设置定义种类。 */
    public void setKind(String kind) {
        this.kind = kind;
    }

    /** 返回规范化 JSON。 */
    public String getCanonicalJson() {
        return canonicalJson;
    }

    /** 设置规范化 JSON。 */
    public void setCanonicalJson(String canonicalJson) {
        this.canonicalJson = canonicalJson;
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
