package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** 角色与菜单关联表。 */
@Entity
@Table(
        name = "sys_role_menu",
        uniqueConstraints =
                @UniqueConstraint(name = "uk_sys_role_menu", columnNames = {"roleId", "menuId"}))
public class SysRoleMenuEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 角色 ID。 */
    @Column(nullable = false)
    private Long roleId;

    /** 菜单 ID。 */
    @Column(nullable = false)
    private Long menuId;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回角色 ID。 */
    public Long getRoleId() {
        return roleId;
    }

    /** 设置角色 ID。 */
    public void setRoleId(Long roleId) {
        this.roleId = roleId;
    }

    /** 返回菜单 ID。 */
    public Long getMenuId() {
        return menuId;
    }

    /** 设置菜单 ID。 */
    public void setMenuId(Long menuId) {
        this.menuId = menuId;
    }
}
