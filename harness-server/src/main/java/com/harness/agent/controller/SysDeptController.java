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

/** 部门管理接口。 */
@RestController
@RequestMapping("/api/system/depts")
public class SysDeptController {

    /** 系统管理服务。 */
    private final SysManagementService service;

    /** 注入系统管理服务。 */
    public SysDeptController(SysManagementService service) {
        this.service = service;
    }

    /** 返回部门树列表。 */
    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermi('system:dept:list')")
    public List<SysManagementService.DeptView> list() {
        return service.listDepts();
    }

    /** 创建部门。 */
    @PostMapping("/add")
    @PreAuthorize("@ss.hasPermi('system:dept:add')")
    public SysManagementService.DeptView create(@RequestBody SysManagementService.DeptInput input) {
        return service.createDept(input);
    }

    /** 更新部门。 */
    @PutMapping("/update/{id}")
    @PreAuthorize("@ss.hasPermi('system:dept:edit')")
    public SysManagementService.DeptView update(
            @PathVariable Long id, @RequestBody SysManagementService.DeptInput input) {
        return service.updateDept(id, input);
    }

    /** 删除部门。 */
    @DeleteMapping("/remove/{id}")
    @PreAuthorize("@ss.hasPermi('system:dept:remove')")
    public void delete(@PathVariable Long id) {
        service.deleteDept(id);
    }
}

