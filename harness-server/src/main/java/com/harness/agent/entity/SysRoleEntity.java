package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 若依式系统角色表。 */
@Entity
@Table(name = "sys_role")
public class SysRoleEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 角色名称。 */
    @Column(nullable = false, length = 64)
    private String roleName;

    /** 角色标识，全局唯一。 */
    @Column(nullable = false, unique = true, length = 100)
    private String roleKey;

    /** 显示顺序。 */
    @Column(nullable = false)
    private Integer roleSort = 0;

    /** 1 全部数据，2 自定义，3 本部门，4 本部门及以下，5 仅本人。 */
    @Column(nullable = false, length = 1)
    private String dataScope = "1";

    /** 0 正常，1 停用。 */
    @Column(nullable = false, length = 1)
    private String status = "0";

    /** 备注。 */
    @Column(length = 500)
    private String remark;

    /** 创建时间。 */
    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** 更新时间。 */
    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回角色名称。 */
    public String getRoleName() {
        return roleName;
    }

    /** 设置角色名称。 */
    public void setRoleName(String roleName) {
        this.roleName = roleName;
    }

    /** 返回角色标识。 */
    public String getRoleKey() {
        return roleKey;
    }

    /** 设置角色标识。 */
    public void setRoleKey(String roleKey) {
        this.roleKey = roleKey;
    }

    /** 返回显示顺序。 */
    public Integer getRoleSort() {
        return roleSort;
    }

    /** 设置显示顺序。 */
    public void setRoleSort(Integer roleSort) {
        this.roleSort = roleSort == null ? 0 : roleSort;
    }

    /** 返回数据权限范围。 */
    public String getDataScope() {
        return dataScope;
    }

    /** 设置数据权限范围。 */
    public void setDataScope(String dataScope) {
        this.dataScope = dataScope;
    }

    /** 返回角色状态。 */
    public String getStatus() {
        return status;
    }

    /** 设置角色状态。 */
    public void setStatus(String status) {
        this.status = status;
    }

    /** 返回备注。 */
    public String getRemark() {
        return remark;
    }

    /** 设置备注。 */
    public void setRemark(String remark) {
        this.remark = remark;
    }

    /** 返回创建时间。 */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** 返回更新时间。 */
    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** 刷新更新时间。 */
    public void touch() {
        updatedAt = Instant.now();
    }
}
