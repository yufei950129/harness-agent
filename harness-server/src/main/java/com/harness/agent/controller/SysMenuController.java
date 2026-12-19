package com.harness.agent.controller;

import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import com.harness.agent.service.SysManagementService;

/** 菜单管理接口。 */
@RestController
@RequestMapping("/api/system/menus")
public class SysMenuController {

    /** 系统管理服务。 */
    private final SysManagementService service;

    /** 注入系统管理服务。 */
    public SysMenuController(SysManagementService service) {
        this.service = service;
    }

    /** 返回菜单树列表。 */
    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermi('system:menu:list')")
    public List<SysManagementService.MenuView> list() {
        return service.listMenus();
    }

    /** 创建菜单或权限。 */
    @PostMapping("/add")
    @PreAuthorize("@ss.hasPermi('system:menu:add')")
    public SysManagementService.MenuView create(@RequestBody SysManagementService.MenuInput input) {
        return service.createMenu(input);
    }

    /** 更新菜单或权限。 */
    @PutMapping("/update/{id}")
    @PreAuthorize("@ss.hasPermi('system:menu:edit')")
    public SysManagementService.MenuView update(
            @PathVariable Long id, @RequestBody SysManagementService.MenuInput input) {
        return service.updateMenu(id, input);
    }

    /** 删除菜单。 */
    @DeleteMapping("/remove/{id}")
    @PreAuthorize("@ss.hasPermi('system:menu:remove')")
    public void delete(@PathVariable Long id) {
        service.deleteMenu(id);
    }
}

