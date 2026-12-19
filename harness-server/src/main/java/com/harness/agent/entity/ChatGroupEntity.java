package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/** 用户私有的对话分组。 */
@Entity
@Table(
        name = "t_chat_groups",
        uniqueConstraints = {
            @UniqueConstraint(
                    name = "uk_chat_group_user_name",
                    columnNames = {"username", "name"})
        })
public class ChatGroupEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 对外使用的稳定分组 ID。 */
    @Column(nullable = false, unique = true, length = 64)
    private String groupId;

    /** 所属用户名；所有查询都必须带该条件。 */
    @Column(nullable = false, length = 64)
    private String username;

    /** 分组显示名称。 */
    @Column(nullable = false, length = 80)
    private String name;

    /** 分组对应的私有工作目录。 */
    @Column(nullable = false, length = 1024)
    private String workspaceDir;

    /** 是否置顶显示。 */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean pinned = false;

    /** 创建时间。 */
    @Column(nullable = false)
    private Instant createdAt;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回分组 ID。 */
    public String getGroupId() {
        return groupId;
    }

    /** 设置分组 ID。 */
    public void setGroupId(String groupId) {
        this.groupId = groupId;
    }

    /** 返回所属用户名。 */
    public String getUsername() {
        return username;
    }

    /** 设置所属用户名。 */
    public void setUsername(String username) {
        this.username = username;
    }

    /** 返回分组名称。 */
    public String getName() {
        return name;
    }

    /** 设置分组名称。 */
    public void setName(String name) {
        this.name = name;
    }

    /** 返回分组工作目录。 */
    public String getWorkspaceDir() {
        return workspaceDir;
    }

    /** 设置分组工作目录。 */
    public void setWorkspaceDir(String workspaceDir) {
        this.workspaceDir = workspaceDir;
    }

    /** 返回是否置顶。 */
    public boolean isPinned() {
        return pinned;
    }

    /** 设置是否置顶。 */
    public void setPinned(boolean pinned) {
        this.pinned = pinned;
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
