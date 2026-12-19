package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** 若依式菜单表，支持目录、菜单和按钮。 */
@Entity
@Table(
        name = "sys_menu",
        indexes = {@Index(name = "idx_sys_menu_parent", columnList = "parentId")})
public class SysMenuEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 父菜单 ID，0 表示顶级。 */
    @Column(nullable = false)
    private Long parentId = 0L;

    /** 菜单名称。 */
    @Column(nullable = false, length = 64)
    private String menuName;

    /** 显示顺序。 */
    @Column(nullable = false)
    private Integer orderNum = 0;

    /** 路由地址。 */
    @Column(length = 200)
    private String path;

    /** 前端组件路径。 */
    @Column(length = 200)
    private String component;

    /** M 目录，C 菜单，F 按钮。 */
    @Column(nullable = false, length = 1)
    private String menuType = "C";

    /** 0 显示，1 隐藏。 */
    @Column(nullable = false, length = 1)
    private String visible = "0";

    /** 0 正常，1 停用。 */
    @Column(nullable = false, length = 1)
    private String status = "0";

    /** 权限标识，例如 system:user:list。 */
    @Column(length = 100)
    private String perms;

    /** 菜单图标。 */
    @Column(length = 100)
    private String icon;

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

    /** 返回父菜单 ID。 */
    public Long getParentId() {
        return parentId == null ? 0L : parentId;
    }

    /** 设置父菜单 ID。 */
    public void setParentId(Long parentId) {
        this.parentId = parentId == null ? 0L : parentId;
    }

    /** 返回菜单名称。 */
    public String getMenuName() {
        return menuName;
    }

    /** 设置菜单名称。 */
    public void setMenuName(String menuName) {
        this.menuName = menuName;
    }

    /** 返回显示顺序。 */
    public Integer getOrderNum() {
        return orderNum;
    }

    /** 设置显示顺序。 */
    public void setOrderNum(Integer orderNum) {
        this.orderNum = orderNum == null ? 0 : orderNum;
    }

    /** 返回路由地址。 */
    public String getPath() {
        return path;
    }

    /** 设置路由地址。 */
    public void setPath(String path) {
        this.path = path;
    }

    /** 返回前端组件路径。 */
    public String getComponent() {
        return component;
    }

    /** 设置前端组件路径。 */
    public void setComponent(String component) {
        this.component = component;
    }

    /** 返回菜单类型。 */
    public String getMenuType() {
        return menuType;
    }

    /** 设置菜单类型。 */
    public void setMenuType(String menuType) {
        this.menuType = menuType;
    }

    /** 返回显示状态。 */
    public String getVisible() {
        return visible;
    }

    /** 设置显示状态。 */
    public void setVisible(String visible) {
        this.visible = visible;
    }

    /** 返回菜单状态。 */
    public String getStatus() {
        return status;
    }

    /** 设置菜单状态。 */
    public void setStatus(String status) {
        this.status = status;
    }

    /** 返回权限标识。 */
    public String getPerms() {
        return perms;
    }

    /** 设置权限标识。 */
    public void setPerms(String perms) {
        this.perms = perms;
    }

    /** 返回菜单图标。 */
    public String getIcon() {
        return icon;
    }

    /** 设置菜单图标。 */
    public void setIcon(String icon) {
        this.icon = icon;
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
