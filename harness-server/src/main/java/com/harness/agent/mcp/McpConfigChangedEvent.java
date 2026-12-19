package com.harness.agent.mcp;

/** MCP 配置变更事件，用于失效已经构建的 Agent 工具缓存。 */
public record McpConfigChangedEvent(String reason) {}
