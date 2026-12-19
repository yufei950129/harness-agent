package com.harness.agent.spi;

/**
 * 与模型提供方无关的模型描述。
 *
 * <p>由上层业务组装，由 {@link ModelProvider} 转换成 AgentScope 的 {@code Model}。</p>
 */
public record ModelConfig(
        String provider, String modelName, String apiKey, String baseUrl, boolean stream) {

    /** 快捷工厂方法，减少调用方样板代码。 */
    public static ModelConfig of(
            String provider, String modelName, String apiKey, String baseUrl, boolean stream) {
        return new ModelConfig(provider, modelName, apiKey, baseUrl, stream);
    }
}
