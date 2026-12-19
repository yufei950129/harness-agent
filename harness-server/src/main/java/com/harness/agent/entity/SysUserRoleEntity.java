package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** 用户与角色关联表。 */
@Entity
@Table(
        name = "sys_user_role",
        uniqueConstraints =
                @UniqueConstraint(name = "uk_sys_user_role", columnNames = {"userId", "roleId"}))
public class SysUserRoleEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 用户 ID。 */
    @Column(nullable = false)
    private Long userId;

    /** 角色 ID。 */
    @Column(nullable = false)
    private Long roleId;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回用户 ID。 */
    public Long getUserId() {
        return userId;
    }

    /** 设置用户 ID。 */
    public void setUserId(Long userId) {
        this.userId = userId;
    }

    /** 返回角色 ID。 */
    public Long getRoleId() {
        return roleId;
    }

    /** 设置角色 ID。 */
    public void setRoleId(Long roleId) {
        this.roleId = roleId;
    }
}
