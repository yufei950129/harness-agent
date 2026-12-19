package com.harness.agent.spi;

import io.agentscope.core.tool.Toolkit;

/**
 * 工具提供方扩展点。
 *
 * <p>实现类负责把若干工具注册进 AgentScope 的 {@link Toolkit}。</p>
 */
public interface ToolProvider extends Plugin {

    /** 向工具集注册当前插件提供的工具。 */
    void register(Toolkit toolkit);
}
