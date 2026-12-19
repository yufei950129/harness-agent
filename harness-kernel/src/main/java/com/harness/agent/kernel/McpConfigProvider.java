package com.harness.agent.kernel;

import io.agentscope.harness.agent.tools.ToolsConfig;

/**
 * MCP 服务配置提供方。
 *
 * <p>把数据库中的 MCP 配置转换成 AgentScope 的 {@link ToolsConfig}。</p>
 */
public interface McpConfigProvider {

    /** 返回当前 MCP 工具配置；没有配置时返回 null。 */
    ToolsConfig toolsConfig();
}
