package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 会话元数据实体：工作区、权限、计划模式、目标和绑定智能体。 */
@Entity
@Table(name = "t_chat_sessions")
public class ChatSessionEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 会话 ID。 */
    @Column(nullable = false, unique = true, length = 64)
    private String sessionId;

    /** 用户自定义会话标题；为空时使用首条消息生成标题。 */
    @Column(length = 200)
    private String title;

    /** 所属用户名。 */
    @Column(nullable = false, length = 64)
    private String username;

    /** 工作区目录。 */
    @Column(nullable = false, length = 512)
    private String workspaceDir;

    /** 权限模式。 */
    @Column(nullable = false, length = 32)
    private String permission;

    /** 是否启用计划模式。 */
    @Column
    private Boolean planMode = false;

    /** 会话目标。 */
    @Column(length = 1000)
    private String goal;

    /** 绑定的自定义智能体 ID。 */
    @Column
    private Long agentId;

    /** 是否置顶显示。 */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean pinned = false;

    /** 是否归档隐藏。 */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean archived = false;

    /** Durable 主 Thread ID。 */
    @Column(length = 64)
    private String durableThreadId;

    /** 最近一次 Durable Turn ID。 */
    @Column(length = 128)
    private String durableTurnId;

    /** 创建时间。 */
    @Column(nullable = false)
    private Instant createdAt;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回会话 ID。 */
    public String getSessionId() {
        return sessionId;
    }

    /** 设置会话 ID。 */
    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    /** 返回会话标题。 */
    public String getTitle() {
        return title;
    }

    /** 设置会话标题。 */
    public void setTitle(String title) {
        this.title = title;
    }

    /** 返回用户名。 */
    public String getUsername() {
        return username;
    }

    /** 设置用户名。 */
    public void setUsername(String username) {
        this.username = username;
    }

    /** 返回工作区目录。 */
    public String getWorkspaceDir() {
        return workspaceDir;
    }

    /** 设置工作区目录。 */
    public void setWorkspaceDir(String workspaceDir) {
        this.workspaceDir = workspaceDir;
    }

    /** 返回权限模式。 */
    public String getPermission() {
        return permission;
    }

    /** 设置权限模式。 */
    public void setPermission(String permission) {
        this.permission = permission;
    }

    /** 返回计划模式开关。 */
    public boolean isPlanMode() {
        return Boolean.TRUE.equals(planMode);
    }

    /** 设置计划模式开关。 */
    public void setPlanMode(boolean planMode) {
        this.planMode = planMode;
    }

    /** 返回会话目标。 */
    public String getGoal() {
        return goal;
    }

    /** 设置会话目标。 */
    public void setGoal(String goal) {
        this.goal = goal;
    }

    /** 返回绑定智能体 ID。 */
    public Long getAgentId() {
        return agentId;
    }

    /** 设置绑定智能体 ID。 */
    public void setAgentId(Long agentId) {
        this.agentId = agentId;
    }

    /** 返回是否置顶。 */
    public boolean isPinned() {
        return pinned;
    }

    /** 设置是否置顶。 */
    public void setPinned(boolean pinned) {
        this.pinned = pinned;
    }

    /** 返回是否归档。 */
    public boolean isArchived() {
        return archived;
    }

    /** 设置是否归档。 */
    public void setArchived(boolean archived) {
        this.archived = archived;
    }

    /** 返回 Durable 主 Thread ID。 */
    public String getDurableThreadId() {
        return durableThreadId;
    }

    /** 设置 Durable 主 Thread ID。 */
    public void setDurableThreadId(String durableThreadId) {
        this.durableThreadId = durableThreadId;
    }

    /** 返回最近一次 Durable Turn ID。 */
    public String getDurableTurnId() {
        return durableTurnId;
    }

    /** 设置最近一次 Durable Turn ID。 */
    public void setDurableTurnId(String durableTurnId) {
        this.durableTurnId = durableTurnId;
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
