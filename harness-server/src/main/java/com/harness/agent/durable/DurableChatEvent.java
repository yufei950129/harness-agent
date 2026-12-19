package com.harness.agent.durable;

import com.fasterxml.jackson.databind.JsonNode;

/** 对前端暴露的 Durable 事件；只有 committed 事件带 cursor。 */
public record DurableChatEvent(
        String type,
        String eventId,
        String cursor,
        String turnId,
        String threadId,
        String messageId,
        String blockId,
        String toolCallId,
        String toolName,
        String status,
        String text,
        String delta,
        JsonNode arguments,
        JsonNode content,
        JsonNode output,
        String error,
        Long occurredAt) {}
