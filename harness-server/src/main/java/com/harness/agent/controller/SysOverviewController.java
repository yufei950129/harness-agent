package com.harness.agent.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import com.harness.agent.service.SysManagementService;

/** 运维管理概览统计接口。 */
@RestController
@RequestMapping("/api/system")
public class SysOverviewController {

    /** 系统管理服务。 */
    private final SysManagementService service;

    /** 注入系统管理服务。 */
    public SysOverviewController(SysManagementService service) {
        this.service = service;
    }

    /** 返回菜单、角色、用户、部门数量统计。 */
    @GetMapping("/overview")
    @PreAuthorize("@ss.hasPermi('system:menu:list')")
    public SysManagementService.Overview overview() {
        return service.overview();
    }
}

