package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** 架构图访问授权码。 */
@Entity
@Table(
        name = "t_architecture_access_codes",
        indexes = {@Index(name = "idx_arch_access_code_enabled", columnList = "enabled")})
public class ArchitectureAccessCodeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 授权码，全局唯一，接口校验时忽略大小写。 */
    @Column(nullable = false, unique = true, length = 64)
    private String code;

    /** 可选备注，用于区分发给谁或用途。 */
    @Column(length = 128)
    private String label;

    /** 是否启用。 */
    @Column(nullable = false)
    private Boolean enabled = true;

    /** 成功验证次数。 */
    @Column(nullable = false)
    private Integer usedCount = 0;

    /** 创建人用户名。 */
    @Column(length = 64)
    private String createdBy;

    /** 创建时间。 */
    @Column(nullable = false)
    private Instant createdAt;

    /** 最近一次验证成功时间。 */
    private Instant lastUsedAt;

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public Boolean getEnabled() {
        return enabled;
    }

    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }

    public Integer getUsedCount() {
        return usedCount;
    }

    public void setUsedCount(Integer usedCount) {
        this.usedCount = usedCount;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }

    public void setLastUsedAt(Instant lastUsedAt) {
        this.lastUsedAt = lastUsedAt;
    }
}
