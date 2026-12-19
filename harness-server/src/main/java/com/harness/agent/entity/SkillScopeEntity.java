package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 技能应用范围设置；没有记录时默认在普通对话中可用。 */
@Entity
@Table(name = "t_skill_scopes")
public class SkillScopeEntity {

    /** 技能名称，主键。 */
    @Id
    @Column(nullable = false, length = 128)
    private String name;

    /** 是否在普通对话中默认可用。 */
    @Column(nullable = false)
    private boolean defaultAvailable;

    /** 更新时间。 */
    @Column(nullable = false)
    private Instant updatedAt;

    /** 返回技能名称。 */
    public String getName() {
        return name;
    }

    /** 设置技能名称。 */
    public void setName(String name) {
        this.name = name;
    }

    /** 返回是否默认可用。 */
    public boolean isDefaultAvailable() {
        return defaultAvailable;
    }

    /** 设置是否默认可用。 */
    public void setDefaultAvailable(boolean defaultAvailable) {
        this.defaultAvailable = defaultAvailable;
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
