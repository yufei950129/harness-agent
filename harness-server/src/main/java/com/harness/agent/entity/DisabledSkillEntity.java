package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 被禁用（列入黑名单）的技能名称实体。 */
@Entity
@Table(name = "t_disabled_skills")
public class DisabledSkillEntity {

	/** 主键，自增。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

	/** 被禁用的技能名称，不可重复。 */
    @Column(nullable = false, unique = true, length = 255)
    private String name;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回被禁用的技能名称。 */
    public String getName() {
        return name;
    }

    /** 设置被禁用的技能名称。 */
    public void setName(String name) {
        this.name = name;
    }
}
