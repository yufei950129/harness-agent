package com.harness.agent.spi;

/**
 * 插件基础接口。
 *
 * <p>所有可替换能力（模型、工具、权限策略）都实现该接口，体现“一切皆插件”的设计。</p>
 */
public interface Plugin {

    /** 插件唯一名称。 */
    String name();

    /** 插件启动钩子，默认空实现。 */
    default void start(PluginContext context) {}

    /** 插件停止钩子，默认空实现。 */
    default void stop() {}
}
