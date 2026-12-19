package com.harness.agent.plugin;

import io.agentscope.core.model.transport.HttpTransport;
import io.agentscope.core.model.transport.HttpTransportConfig;
import io.agentscope.core.model.transport.JdkHttpTransport;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 模型调用专用的 HTTP 传输。
 *
 * <p>不使用 AgentScope 默认的 Reactor Netty 传输，避免 Spring 关闭或 DevTools
 * 热重启时提前销毁共享 EventLoop，导致仍在 DNS 解析的模型请求抛出
 * {@code RejectedExecutionException: event executor terminated}。</p>
 */
@Configuration
public class ModelHttpTransportConfiguration {

    /** 所有模型 Provider 共享一个有明确 Spring 生命周期的 JDK HTTP 传输。 */
    @Bean(destroyMethod = "close")
    public HttpTransport modelHttpTransport() {
        return JdkHttpTransport.builder()
                .config(HttpTransportConfig.defaults())
                .build();
    }
}
