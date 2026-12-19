package com.harness.agent.controller;

import com.harness.agent.service.SystemPromptService;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

/** 当前用户系统提示词配置接口。 */
@RestController
@RequestMapping("/api/system-prompt")
public class SystemPromptController {

    /** 系统提示词服务。 */
    private final SystemPromptService service;

    /** 注入系统提示词服务。 */
    public SystemPromptController(SystemPromptService service) {
        this.service = service;
    }

    /** 返回当前用户提示词与默认提示词。 */
    @GetMapping("/get")
    @PreAuthorize("@ss.hasPermi('prompt:manage')")
    public Map<String, String> get() {
        return Map.of(
                "prompt", service.current(currentUsername()),
                "defaultPrompt", service.defaultValue());
    }

    /** 更新当前用户的系统提示词。 */
    @PutMapping("/update")
    @PreAuthorize("@ss.hasPermi('prompt:edit')")
    public Map<String, String> update(@RequestBody Map<String, String> body) {
        return Map.of("prompt", service.update(currentUsername(), body.get("prompt")));
    }

    /** 获取当前登录用户名。 */
    private String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }
}
