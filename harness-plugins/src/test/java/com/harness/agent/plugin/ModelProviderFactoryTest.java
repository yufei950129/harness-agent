package com.harness.agent.plugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.harness.agent.spi.ModelConfig;
import io.agentscope.core.model.transport.HttpTransport;
import io.agentscope.core.model.transport.HttpTransportConfig;
import io.agentscope.core.model.transport.JdkHttpTransport;
import org.junit.jupiter.api.Test;

class ModelProviderFactoryTest {

    @Test
    void createsOpenAiAnthropicAndOllamaModels() {
        HttpTransport transport =
                JdkHttpTransport.builder().config(HttpTransportConfig.defaults()).build();
        try {
            OpenAIModelProvider openai = new OpenAIModelProvider(transport);
            assertEquals("openai", openai.name());
            assertNotNull(
                    openai.createModel(
                            ModelConfig.of(
                                    "openai",
                                    "gpt-4o",
                                    "test-openai-key",
                                    "https://api.openai.com/v1",
                                    true)));

            AnthropicModelProvider anthropic = new AnthropicModelProvider();
            assertEquals("anthropic", anthropic.name());
            assertNotNull(
                    anthropic.createModel(
                            ModelConfig.of(
                                    "anthropic",
                                    "claude-sonnet-4.5",
                                    "test-anthropic-key",
                                    "https://api.anthropic.com",
                                    true)));

            OllamaModelProvider ollama = new OllamaModelProvider(transport);
            assertEquals("ollama", ollama.name());
            assertNotNull(
                    ollama.createModel(
                            ModelConfig.of(
                                    "ollama",
                                    "qwen2.5:7b",
                                    "",
                                    "http://localhost:11434",
                                    true)));
        } finally {
            transport.close();
        }
    }
}
