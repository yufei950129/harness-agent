package com.harness.agent.plugin;

import com.harness.agent.spi.ModelConfig;
import com.harness.agent.spi.ModelProvider;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.transport.HttpTransport;
import io.agentscope.extensions.model.ollama.OllamaChatModel;
import org.springframework.stereotype.Component;

/** Ollama 本地模型提供方，无需 API Key。 */
@Component
public class OllamaModelProvider implements ModelProvider {

    /** 共享 HTTP 传输层。 */
    private final HttpTransport httpTransport;

    /** 注入 HTTP 传输层。 */
    public OllamaModelProvider(HttpTransport modelHttpTransport) {
        this.httpTransport = modelHttpTransport;
    }

    /** 插件名称。 */
    @Override
    public String name() {
        return "ollama";
    }

    /** 根据配置构建 Ollama 聊天模型。 */
    @Override
    public Model createModel(ModelConfig config) {
        return OllamaChatModel.builder()
                .modelName(config.modelName())
                .baseUrl(config.baseUrl())
                .stream(config.stream())
                .httpTransport(httpTransport)
                .build();
    }
}
