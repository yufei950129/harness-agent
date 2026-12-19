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

/** 角色管理接口。 */
@RestController
@RequestMapping("/api/system/roles")
public class SysRoleController {

    /** 系统管理服务。 */
    private final SysManagementService service;

    /** 注入系统管理服务。 */
    public SysRoleController(SysManagementService service) {
        this.service = service;
    }

    /** 返回角色列表。 */
    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermi('system:role:list')")
    public List<SysManagementService.RoleView> list() {
        return service.listRoles();
    }

    /** 创建角色。 */
    @PostMapping("/add")
    @PreAuthorize("@ss.hasPermi('system:role:add')")
    public SysManagementService.RoleView create(@RequestBody SysManagementService.RoleInput input) {
        return service.createRole(input);
    }

    /** 更新角色及其菜单权限。 */
    @PutMapping("/update/{id}")
    @PreAuthorize("@ss.hasPermi('system:role:edit')")
    public SysManagementService.RoleView update(
            @PathVariable Long id, @RequestBody SysManagementService.RoleInput input) {
        return service.updateRole(id, input);
    }

    /** 删除角色。 */
    @DeleteMapping("/remove/{id}")
    @PreAuthorize("@ss.hasPermi('system:role:remove')")
    public void delete(@PathVariable Long id) {
        service.deleteRole(id);
    }
}

