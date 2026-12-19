package com.harness.agent.plugin;

import com.harness.agent.spi.ModelConfig;
import com.harness.agent.spi.ModelProvider;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.transport.HttpTransport;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.formatter.DeepSeekFormatter;
import org.springframework.stereotype.Component;

/** DeepSeek 模型提供方，使用 OpenAI 兼容接口构建聊天模型。 */
@Component
public class DeepSeekModelProvider implements ModelProvider {

    /** 共享 HTTP 传输层。 */
    private final HttpTransport httpTransport;

    /** 注入 HTTP 传输层。 */
    public DeepSeekModelProvider(HttpTransport modelHttpTransport) {
        this.httpTransport = modelHttpTransport;
    }

    /** 插件名称。 */
    @Override
    public String name() {
        return "deepseek";
    }

    /** 根据配置构建 DeepSeek 模型。 */
    @Override
    public Model createModel(ModelConfig config) {
        return OpenAIChatModel.builder()
                .apiKey(config.apiKey())
                .modelName(config.modelName())
                .stream(config.stream())
                .baseUrl(config.baseUrl())
                .formatter(new DeepSeekFormatter())
                .httpTransport(httpTransport)
                .build();
    }
}
