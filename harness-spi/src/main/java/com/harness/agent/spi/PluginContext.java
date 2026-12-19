package com.harness.agent.spi;

/**
 * 暴露给插件的运行时服务上下文。
 */
public interface PluginContext {

    /** 当前运行模式。 */
    HarnessMode mode();

    /** 按类型获取运行时服务。 */
    <T> T service(Class<T> type);

    /** 发布一条运行时事件。 */
    void publish(Object event);
}
