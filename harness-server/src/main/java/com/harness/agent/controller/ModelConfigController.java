package com.harness.agent.controller;

import com.harness.agent.service.GlobalModelService;
import com.harness.agent.service.GlobalModelService.ModelSettings;
import com.harness.agent.service.GlobalModelService.UpdateModelSettings;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/model")
/** 全局模型读取与运维统一模型配置接口。 */
public class ModelConfigController {

    private final GlobalModelService model;

    public ModelConfigController(GlobalModelService model) {
        this.model = model;
    }

    /** 模型提供方选项。 */
    record ModelOption(
            String provider, String label, boolean needsApiKey, List<String> models) {}

    /** 聊天界面使用的当前模型视图。 */
    record ModelConfig(String provider, String modelName, String baseUrl) {}

    /** 返回可选模型提供方列表。 */
    @GetMapping("/options")
    public List<ModelOption> options() {
        return List.of(
                new ModelOption(
                        "openai",
                        "OpenAI",
                        true,
                        List.of("gpt-4o", "gpt-4.1", "gpt-4o-mini")),
                new ModelOption(
                        "anthropic",
                        "Anthropic",
                        true,
                        List.of("claude-sonnet-5-5", "claude-sonnet-4.5", "claude-opus-4.1")),
                new ModelOption(
                        "ollama",
                        "Ollama",
                        false,
                        List.of("qwen2.5:7b", "deepseek-r1:7b")));
    }

    /** 所有已登录对话统一读取当前模型。 */
    @GetMapping("/config")
    @PreAuthorize("isAuthenticated()")
    public ModelConfig getConfig() {
        return new ModelConfig(model.provider(), model.modelName(), model.baseUrl());
    }

    /** 运维读取统一模型配置。 */
    @GetMapping("/settings")
    @PreAuthorize("@ss.hasPermi('system:model:manage')")
    public ModelSettings settings() {
        return model.settings();
    }

    /** 运维修改统一模型配置并通知所有运行时缓存。 */
    @PutMapping("/settings")
    @PreAuthorize("@ss.hasPermi('system:model:edit')")
    public ModelSettings update(
            @RequestBody UpdateModelSettings request, Authentication authentication) {
        return model.update(request, authentication == null ? "system" : authentication.getName());
    }
}
