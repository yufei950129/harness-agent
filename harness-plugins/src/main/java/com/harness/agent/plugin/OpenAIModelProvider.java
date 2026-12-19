package com.harness.agent.plugin;

import com.harness.agent.spi.ModelConfig;
import com.harness.agent.spi.ModelProvider;
import io.agentscope.core.model.Model;
import io.agentscope.core.model.transport.HttpTransport;
import io.agentscope.extensions.model.openai.OpenAIChatModel;
import io.agentscope.extensions.model.openai.compat.deepseek.DeepSeekFormatter;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** OpenAI Chat Completions 及 OpenAI 兼容格式接口的模型提供方。 */
@Component
public class OpenAIModelProvider implements ModelProvider {

    /** 共享 HTTP 传输层。 */
    private final HttpTransport httpTransport;

    /** 注入 HTTP 传输层。 */
    public OpenAIModelProvider(HttpTransport modelHttpTransport) {
        this.httpTransport = modelHttpTransport;
    }

    /** 插件名称。 */
    @Override
    public String name() {
        return "openai";
    }

    /** 根据配置构建 OpenAI Chat Completions 模型，支持自定义兼容接口地址。 */
    @Override
    public Model createModel(ModelConfig config) {
        OpenAIChatModel.Builder builder =
                OpenAIChatModel.builder()
                        .apiKey(config.apiKey())
                        .modelName(config.modelName())
                        .stream(config.stream())
                        .baseUrl(config.baseUrl())
                        .httpTransport(httpTransport);
        String modelName = config.modelName() == null ? "" : config.modelName().toLowerCase(Locale.ROOT);
        if (modelName.contains("deepseek")) {
            // DeepSeek 使用 OpenAI 兼容格式，但思考模式下需要回传 reasoning_content。
            builder.formatter(new DeepSeekFormatter());
        }
        return builder.build();
    }
}
