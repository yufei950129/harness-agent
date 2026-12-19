package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 用户配置的技能仓库实体。 */
@Entity
@Table(name = "t_skill_repositories")
public class SkillRepositoryEntity {

	/** 主键，自增。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

	/** 仓库类型（filesystem/classpath/git/mysql）。 */
    @Column(nullable = false, length = 32)
    private String type;

	/** 仓库位置（目录路径、classpath 或 Git 地址）。 */
    @Column(nullable = false, length = 1024)
    private String location;

	/** 创建时间。 */
    @Column(nullable = false)
    private Instant createdAt;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回仓库类型。 */
    public String getType() {
        return type;
    }

    /** 设置仓库类型。 */
    public void setType(String type) {
        this.type = type;
    }

    /** 返回仓库位置。 */
    public String getLocation() {
        return location;
    }

    /** 设置仓库位置。 */
    public void setLocation(String location) {
        this.location = location;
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
