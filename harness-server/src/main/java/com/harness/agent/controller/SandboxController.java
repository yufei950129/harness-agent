package com.harness.agent.controller;

import com.harness.agent.service.SandboxConfigService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/sandbox")
/** 沙箱状态接口。 */
public class SandboxController {

    /** 沙箱配置服务。 */
    private final SandboxConfigService service;

    /** 注入沙箱配置服务。 */
    public SandboxController(SandboxConfigService service) {
        this.service = service;
    }

    /** 返回当前沙箱配置摘要。 */
    @GetMapping("/info")
    @PreAuthorize("@ss.hasPermi('system:sandbox:view')")
    public Map<String, Object> info() {
        return service.info();
    }
}
