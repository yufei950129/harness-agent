package com.harness.agent.controller;

import com.harness.agent.digitalhuman.DigitalHumanService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 对话端读取当前生效数字人配置。 */
@RestController
@RequestMapping("/api/digital-human")
public class DigitalHumanActiveController {

    private final DigitalHumanService service;

    public DigitalHumanActiveController(DigitalHumanService service) {
        this.service = service;
    }

    @GetMapping("/active")
    @PreAuthorize("isAuthenticated()")
    public DigitalHumanService.ActiveProfile active() {
        return service.active();
    }
}
