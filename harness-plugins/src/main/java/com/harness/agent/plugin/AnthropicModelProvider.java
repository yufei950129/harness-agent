package com.harness.agent.plugin;

import com.harness.agent.spi.ModelConfig;
import com.harness.agent.spi.ModelProvider;
import io.agentscope.core.model.Model;
import io.agentscope.extensions.model.anthropic.AnthropicChatModel;
import org.springframework.stereotype.Component;

/** Anthropic Messages API 及 Anthropic 兼容格式接口的模型提供方。 */
@Component
public class AnthropicModelProvider implements ModelProvider {

    /** 插件名称。 */
    @Override
    public String name() {
        return "anthropic";
    }

    /** 根据配置构建 Anthropic Messages 模型，支持自定义兼容接口地址。 */
    @Override
    public Model createModel(ModelConfig config) {
        AnthropicChatModel.Builder builder =
                AnthropicChatModel.builder()
                        .apiKey(config.apiKey())
                        .modelName(config.modelName())
                        .stream(config.stream());
        if (config.baseUrl() != null && !config.baseUrl().isBlank()) {
            builder.baseUrl(config.baseUrl());
        }
        return builder.build();
    }
}
