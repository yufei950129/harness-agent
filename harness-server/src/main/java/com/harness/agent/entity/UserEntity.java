package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 用户账号持久化实体；模型配置统一由运维模型配置表维护。 */
@Entity
@Table(name = "t_users")
public class UserEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 用户名，全局唯一。 */
    @Column(nullable = false, unique = true, length = 64)
    private String username;

    /** 密码哈希（BCrypt）。 */
    @Column(nullable = false)
    private String passwordHash;

    /** 创建时间。 */
    @Column(nullable = false)
    private Instant createdAt;

    /** 默认工作区目录。 */
    @Column(length = 512)
    private String workspaceDir = ".agentscope/workspace";

    /** 昵称，空值时显示用户名。 */
    @Column(length = 64)
    private String nickname;

    /** 所属部门，0 或空表示未分配。 */
    private Long deptId;

    /** 手机号。 */
    @Column(length = 32)
    private String phone;

    /** 邮箱。 */
    @Column(length = 128)
    private String email;

    /** 若依状态约定：0 正常，1 停用。 */
    @Column(length = 1)
    private String status = "0";

    /** 备注。 */
    @Column(length = 500)
    private String remark;

    /** 当前用户自定义的系统提示词；空值使用 application.yml 默认值。 */
    @Column(columnDefinition = "text")
    private String sysPrompt;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回用户名。 */
    public String getUsername() {
        return username;
    }

    /** 设置用户名。 */
    public void setUsername(String username) {
        this.username = username;
    }

    /** 返回密码哈希。 */
    public String getPasswordHash() {
        return passwordHash;
    }

    /** 设置密码哈希。 */
    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    /** 返回创建时间。 */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** 设置创建时间。 */
    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    /** 返回工作区，空值时返回默认值。 */
    public String getWorkspaceDir() {
        return workspaceDir == null || workspaceDir.isBlank() ? ".agentscope/workspace" : workspaceDir;
    }

    /** 设置工作区。 */
    public void setWorkspaceDir(String workspaceDir) {
        this.workspaceDir = workspaceDir;
    }

    /** 返回昵称，空值时回退用户名。 */
    public String getNickname() {
        return nickname == null || nickname.isBlank() ? username : nickname;
    }

    /** 设置昵称。 */
    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    /** 返回部门 ID。 */
    public Long getDeptId() {
        return deptId;
    }

    /** 设置部门 ID。 */
    public void setDeptId(Long deptId) {
        this.deptId = deptId;
    }

    /** 返回手机号。 */
    public String getPhone() {
        return phone;
    }

    /** 设置手机号。 */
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

    /** 返回账号状态，空值视为正常。 */
    public String getStatus() {
        return status == null || status.isBlank() ? "0" : status;
    }

    /** 设置账号状态。 */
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

    /** 返回自定义系统提示词。 */
    public String getSysPrompt() {
        return sysPrompt;
    }

    /** 设置自定义系统提示词。 */
    public void setSysPrompt(String sysPrompt) {
        this.sysPrompt = sysPrompt;
    }
}
    /** 用户名，全局唯一。 */
    /** 密码哈希。 */
    /** 创建时间。 */
    /** 模型提供方。 */
    /** 模型名称。 */
    /** API Key。 */
    /** 模型 Base URL。 */
    /** 默认工作区。 */
