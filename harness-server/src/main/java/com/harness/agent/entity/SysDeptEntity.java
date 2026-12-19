package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** 若依式部门表。 */
@Entity
@Table(
        name = "sys_dept",
        indexes = {@Index(name = "idx_sys_dept_parent", columnList = "parentId")})
public class SysDeptEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 父部门 ID，0 表示顶级。 */
    @Column(nullable = false)
    private Long parentId = 0L;

    /** 祖级链，例如 0,1,3。 */
    @Column(nullable = false, length = 500)
    private String ancestors = "0";

    /** 部门名称。 */
    @Column(nullable = false, length = 64)
    private String deptName;

    /** 显示顺序。 */
    @Column(nullable = false)
    private Integer orderNum = 0;

    /** 负责人。 */
    @Column(length = 64)
    private String leader;

    /** 联系电话。 */
    @Column(length = 32)
    private String phone;

    /** 邮箱。 */
    @Column(length = 128)
    private String email;

    /** 0 正常，1 停用。 */
    @Column(nullable = false, length = 1)
    private String status = "0";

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

    /** 返回父部门 ID。 */
    public Long getParentId() {
        return parentId == null ? 0L : parentId;
    }

    /** 设置父部门 ID。 */
    public void setParentId(Long parentId) {
        this.parentId = parentId == null ? 0L : parentId;
    }

    /** 返回祖级链。 */
    public String getAncestors() {
        return ancestors;
    }

    /** 设置祖级链。 */
    public void setAncestors(String ancestors) {
        this.ancestors = ancestors;
    }

    /** 返回部门名称。 */
    public String getDeptName() {
        return deptName;
    }

    /** 设置部门名称。 */
    public void setDeptName(String deptName) {
        this.deptName = deptName;
    }

    /** 返回显示顺序。 */
    public Integer getOrderNum() {
        return orderNum;
    }

    /** 设置显示顺序。 */
    public void setOrderNum(Integer orderNum) {
        this.orderNum = orderNum == null ? 0 : orderNum;
    }

    /** 返回负责人。 */
    public String getLeader() {
        return leader;
    }

    /** 设置负责人。 */
    public void setLeader(String leader) {
        this.leader = leader;
    }

    /** 返回联系电话。 */
    public String getPhone() {
        return phone;
    }

    /** 设置联系电话。 */
    public void setPhone(String phone) {
        this.phone = phone;
    }

    /** 返回邮箱。 */
    public String getEmail() {
        return email;
    }

    /** 设置邮箱。 */
    public void setEmail(String email) {
        this.email = email;
    }

    /** 返回部门状态。 */
    public String getStatus() {
        return status;
    }

    /** 设置部门状态。 */
    public void setStatus(String status) {
        this.status = status;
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
