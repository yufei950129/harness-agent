package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 数据库执行租约，用于多副本之间的互斥。 */
@Entity
@Table(name = "t_execution_leases")
public class ExecutionLeaseEntity {

    /** 租约键，主键。 */
    @Id
    @Column(nullable = false, length = 255)
    private String lockKey;

    /** 租约过期时间。 */
    @Column(nullable = false)
    private Instant expiresAt;

    /** 租约持有者令牌。 */
    @Column(name = "lease_token", nullable = false, length = 64)
    private String leaseToken;

    /** 最近更新时间。 */
    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    /** JPA 反序列化用无参构造。 */
    public ExecutionLeaseEntity() {}

    /** 以租约键、过期时间与令牌构造租约。 */
    public ExecutionLeaseEntity(String lockKey, Instant expiresAt, String leaseToken) {
        this.lockKey = lockKey;
        this.expiresAt = expiresAt;
        this.leaseToken = leaseToken;
    }

    /** 返回租约键。 */
    public String getLockKey() {
        return lockKey;
    }

    /** 设置租约键。 */
    public void setLockKey(String lockKey) {
        this.lockKey = lockKey;
    }

    /** 返回过期时间。 */
    public Instant getExpiresAt() {
        return expiresAt;
    }

    /** 设置过期时间。 */
    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    /** 返回持有者令牌。 */
    public String getLeaseToken() {
        return leaseToken;
    }

    /** 设置持有者令牌。 */
    public void setLeaseToken(String leaseToken) {
        this.leaseToken = leaseToken;
    }

    /** 返回最近更新时间。 */
    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** 设置最近更新时间。 */
    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
