package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 通过管理界面手动创建、由 PostgreSQL 共享存储的技能。 */
@Entity
@Table(name = "t_manual_skills")
public class ManualSkillEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 技能名称，全局唯一。 */
    @Column(nullable = false, unique = true, length = 128)
    private String name;

    /** 技能描述。 */
    @Column(nullable = false, length = 2048)
    private String description;

    /** 版本说明。 */
    @Column(length = 2048)
    private String versionNote;

    /** SKILL.md 文本内容。 */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    /** 创建时间。 */
    @Column(nullable = false)
    private Instant createdAt;

    /** 更新时间。 */
    @Column(nullable = false)
    private Instant updatedAt;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回技能名称。 */
    public String getName() {
        return name;
    }

    /** 设置技能名称。 */
    public void setName(String name) {
        this.name = name;
    }

    /** 返回技能描述。 */
    public String getDescription() {
        return description;
    }

    /** 设置技能描述。 */
    public void setDescription(String description) {
        this.description = description;
    }

    /** 返回版本说明。 */
    public String getVersionNote() {
        return versionNote;
    }

    /** 设置版本说明。 */
    public void setVersionNote(String versionNote) {
        this.versionNote = versionNote;
    }

    /** 返回 SKILL.md 内容。 */
    public String getContent() {
        return content;
    }

    /** 设置 SKILL.md 内容。 */
    public void setContent(String content) {
        this.content = content;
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
}
