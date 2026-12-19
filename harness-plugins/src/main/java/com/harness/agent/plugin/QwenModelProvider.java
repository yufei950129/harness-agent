package com.harness.agent.plugin;

import com.harness.agent.spi.ModelConfig;
import com.harness.agent.spi.ModelProvider;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.transport.HttpTransport;
import io.agentscope.extensions.model.dashscope.DashScopeChatModel;
import org.springframework.stereotype.Component;

/** 通义千问（DashScope）模型提供方。 */
@Component
public class QwenModelProvider implements ModelProvider {

    /** 共享 HTTP 传输层。 */
    private final HttpTransport httpTransport;

    /** 注入 HTTP 传输层。 */
    public QwenModelProvider(HttpTransport modelHttpTransport) {
        this.httpTransport = modelHttpTransport;
    }

    /** 插件名称。 */
    @Override
    public String name() {
        return "qwen";
    }

    /** 根据配置构建 DashScope 聊天模型，支持自定义 Base URL。 */
    @Override
    public Model createModel(ModelConfig config) {
        DashScopeChatModel.Builder builder =
                DashScopeChatModel.builder()
                        .apiKey(config.apiKey())
                        .modelName(config.modelName())
                        .stream(config.stream())
                        .httpTransport(httpTransport);
        if (config.baseUrl() != null && !config.baseUrl().isBlank()) {
            builder.baseUrl(config.baseUrl());
        }
        return builder.build();
    }
}
