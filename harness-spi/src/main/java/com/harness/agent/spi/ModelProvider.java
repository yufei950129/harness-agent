package com.harness.agent.spi;

import io.agentscope.core.model.Model;

/**
 * 模型提供方扩展点。
 *
 * <p>实现类负责把统一的 {@link ModelConfig} 构造成具体厂商的 {@link Model}。</p>
 */
public interface ModelProvider extends Plugin {

    /** 根据模型配置创建底层聊天模型。 */
    Model createModel(ModelConfig config);
}
