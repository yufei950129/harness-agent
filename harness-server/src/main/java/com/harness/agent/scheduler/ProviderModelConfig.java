package com.harness.agent.scheduler;

import com.harness.agent.kernel.AgentFactory;
import com.harness.agent.spi.ModelConfig;
import io.agentscope.core.model.Model;

/** 把我的 {@link ModelConfig} 桥接到 AgentScope 调度器的 {@code ModelConfig} 契约。 */
public class ProviderModelConfig implements io.agentscope.extensions.scheduler.config.ModelConfig {

	/** 应用侧模型配置。 */
    private final ModelConfig config;
	/** 智能体工厂，用于真正创建模型。 */
    private final AgentFactory factory;

	/** 构造桥接对象。 */
    public ProviderModelConfig(ModelConfig config, AgentFactory factory) {
        this.config = config;
        this.factory = factory;
    }

	/** 返回模型名称。 */
    @Override
    public String getModelName() {
        return config.modelName();
    }

	/** 通过工厂创建底层模型实例。 */
    @Override
    public Model createModel() {
        return factory.resolveModel(config);
    }
}
