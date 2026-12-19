package com.harness.agent.spi;

/** 会话轻量摘要，供历史列表展示标题、更新时间和消息数量。 */
public record SessionSummary(String sessionId, String title, long updatedAt, int messageCount) {}
