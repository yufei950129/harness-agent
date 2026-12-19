package com.harness.agent.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.durable.DurableTypes.PublicEvent;
import io.agentscope.durable.DurableTypes.SessionKey;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DurableProcessTimelineTest {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Test
    void preservesThinkingVisibleUpdatesAndToolsInOriginalOrder() throws Exception {
        DurableChatService.TurnStepTrace trace = new DurableChatService.TurnStepTrace();
        trace.accept(message("1", "m1", "先检查当前状态。", "我先检查一下现场。"));
        trace.accept(tool("2", "call-1", "exec", "RUNNING", null));
        trace.accept(message("3", "m2", "进程已经拉起。", "等它加载完成。"));
        trace.accept(tool("4", "call-1", "exec", "SUCCEEDED", "加载完成"));
        trace.accept(message("5", "m-final", "整理最终答案。", "最终回答正文"));

        List<Map<String, Object>> timeline = trace.timeline("最终回答正文", "m-final");

        assertEquals(
                List.of("thinking", "text", "tool", "thinking", "text", "thinking"),
                timeline.stream().map(item -> item.get("kind")).toList());
        assertEquals("先检查当前状态。", timeline.get(0).get("text"));
        assertEquals("我先检查一下现场。", timeline.get(1).get("text"));
        assertEquals("call-1", timeline.get(2).get("toolCallId"));
        assertEquals("done", timeline.get(2).get("status"));
        assertEquals("加载完成", timeline.get(2).get("result"));
        assertEquals("进程已经拉起。", timeline.get(3).get("text"));
        assertEquals("等它加载完成。", timeline.get(4).get("text"));
        assertEquals("整理最终答案。", timeline.get(5).get("text"));
        assertTrue(timeline.stream().noneMatch(item -> "最终回答正文".equals(item.get("text"))));
    }

    private static PublicEvent message(
            String sequence, String messageId, String thinking, String text) throws Exception {
        String data =
                JSON.writeValueAsString(
                        Map.of(
                                "messageId",
                                messageId,
                                "message",
                                Map.of(
                                        "thinking", List.of(thinking),
                                        "content", List.of(Map.of("text", text)))));
        return event(sequence, "message.completed", data);
    }

    private static PublicEvent tool(
            String sequence,
            String callId,
            String name,
            String status,
            String result)
            throws Exception {
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("callId", callId);
        data.put("name", name);
        data.put("status", status);
        if (result != null) data.put("content", result);
        return event(sequence, "tool.call.updated", JSON.writeValueAsString(data));
    }

    private static PublicEvent event(String sequence, String type, String data) throws Exception {
        return new PublicEvent(
                "1",
                "event-" + sequence,
                new SessionKey("harness", "session-1"),
                "main",
                "turn-1",
                "run-1",
                "step-1",
                sequence,
                "cursor-" + sequence,
                System.currentTimeMillis(),
                type,
                JSON.readTree(data));
    }
}
