package com.harness.agent.controller;

import com.fasterxml.jackson.databind.JsonNode;
import io.agentscope.durable.DurableException;
import java.util.List;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import com.harness.agent.service.DurableAdminService;

/** Durable Session、Thread、Turn、Run、Step 的运维与排查接口。 */
@RestController
@RequestMapping("/api/durable")
@ConditionalOnProperty(prefix = "harness.durable", name = "enabled", havingValue = "true")
public class DurableAdminController {

    /** Durable 运维查询与控制服务。 */
    private final DurableAdminService service;

    /** 注入 Durable 运维服务。 */
    public DurableAdminController(DurableAdminService service) {
        this.service = service;
    }

    /** 创建 Thread 请求体。 */
    record ThreadRequest(String threadId) {}

    /** 提交 Turn 请求体。 */
    record SubmitRequest(String requestId, String text) {}

    /** 带文本的控制请求体（steer / inject）。 */
    record TextControlRequest(String requestId, String text) {}

    /** 仅请求 ID 的控制请求体（cancel / pause）。 */
    record BasicControlRequest(String requestId) {}

    /** 恢复请求体，携带观察到的修订号。 */
    record ResumeRequest(String requestId, long expectedRevision) {}

    /** 撤回请求体，携带信号 ID。 */
    record WithdrawRequest(String requestId, String signalId) {}

    /** 审批或交互答复请求体。 */
    record RespondRequest(
            String requestId,
            String interactionId,
            JsonNode response,
            Boolean approved) {}

    /** 人工工具结果请求体。 */
    record ToolResponseRequest(
            String requestId,
            String interactionId,
            boolean error,
            String text) {}

    /** 自定义信号请求体。 */
    record SignalRequest(String requestId, String key, JsonNode value) {}

    /** 取消后工具结果核实请求体。 */
    record ReconcileToolRequest(
            String requestId,
            String callId,
            String text,
            String evidenceRef) {}

    /** 检查点恢复与派生请求体。 */
    record CheckpointRequest(
            String requestId,
            long position,
            long expectedPosition,
            String targetThreadId,
            String targetSessionId) {}

    /** 返回 Durable 运行时能力描述。 */
    @GetMapping("/capabilities")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public JsonNode capabilities() {
        return service.capabilities();
    }

    /** 分页列出当前用户可见的 Durable 会话。 */
    @GetMapping("/sessions/list")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public Object sessions(
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "50") int limit) {
        return service.listSessions(currentUsername(), cursor, limit);
    }

    /** 返回会话详情。 */
    @GetMapping("/sessions/detail/{sessionId}")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public Object session(@PathVariable String sessionId) {
        return service.session(currentUsername(), sessionId);
    }

    /** 返回会话聚合快照。 */
    @GetMapping("/sessions/{sessionId}/snapshot")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public Object snapshot(@PathVariable String sessionId) {
        return service.sessionSnapshot(currentUsername(), sessionId);
    }

    /** 关闭会话。 */
    @PostMapping("/sessions/close/{sessionId}")
    @PreAuthorize("@ss.hasPermi('durable:control')")
    public Object closeSession(@PathVariable String sessionId) {
        return service.closeSession(currentUsername(), sessionId);
    }

    /** 分页列出会话下的 Thread。 */
    @GetMapping("/sessions/{sessionId}/threads/list")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public Object threads(
            @PathVariable String sessionId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "50") int limit) {
        return service.threads(currentUsername(), sessionId, cursor, limit);
    }

    /** 创建子 Thread。 */
    @PostMapping("/sessions/{sessionId}/threads/add")
    @PreAuthorize("@ss.hasPermi('durable:control')")
    public Object createThread(
            @PathVariable String sessionId, @RequestBody ThreadRequest request) {
        return service.createThread(currentUsername(), sessionId, request.threadId());
    }

    /** 返回 Thread 详情。 */
    @GetMapping("/sessions/{sessionId}/threads/detail/{threadId}")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public Object thread(
            @PathVariable String sessionId, @PathVariable String threadId) {
        return service.thread(currentUsername(), sessionId, threadId);
    }

    /** 关闭 Thread。 */
    @PostMapping("/sessions/{sessionId}/threads/close/{threadId}")
    @PreAuthorize("@ss.hasPermi('durable:control')")
    public Object closeThread(
            @PathVariable String sessionId, @PathVariable String threadId) {
        return service.closeThread(currentUsername(), sessionId, threadId);
    }

    /** 分页列出 Thread 下的 Turn。 */
    @GetMapping("/sessions/{sessionId}/threads/{threadId}/turns/list")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public Object turns(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "50") int limit) {
        return service.turns(currentUsername(), sessionId, threadId, cursor, limit);
    }

    /** 向 Thread 提交新 Turn。 */
    @PostMapping("/sessions/{sessionId}/threads/{threadId}/turns/submit")
    @PreAuthorize("@ss.hasPermi('durable:control') or @ss.hasPermi('agent:chat:send')")
    public Object submit(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @RequestBody SubmitRequest request) {
        return service.submit(
                currentUsername(),
                sessionId,
                threadId,
                request.requestId(),
                request.text());
    }

    /** 分页读取 Thread 的公开历史消息。 */
    @GetMapping("/sessions/{sessionId}/threads/{threadId}/history/list")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public Object history(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "100") int limit) {
        return service.history(currentUsername(), sessionId, threadId, cursor, limit);
    }

    /** 返回 Turn 详情。 */
    @GetMapping("/sessions/{sessionId}/threads/{threadId}/turns/detail/{turnId}")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public Object turn(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId) {
        return service.turn(currentUsername(), sessionId, threadId, turnId);
    }

    /** 返回 Turn 执行进度与等待条件。 */
    @GetMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/progress")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public Object progress(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId) {
        return service.turnProgress(currentUsername(), sessionId, threadId, turnId);
    }

    /** 分页列出 Turn 下的 Run。 */
    @GetMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/runs/list")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public Object runs(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "50") int limit) {
        return service.runs(
                currentUsername(), sessionId, threadId, turnId, cursor, limit);
    }

    /** 返回 Run 详情。 */
    @GetMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/runs/detail/{runId}")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public Object run(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId,
            @PathVariable String runId) {
        return service.run(currentUsername(), sessionId, threadId, turnId, runId);
    }

    /** 分页列出 Run 下的 Step。 */
    @GetMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/runs/{runId}/steps/list")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public Object steps(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId,
            @PathVariable String runId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "100") int limit) {
        return service.steps(
                currentUsername(), sessionId, threadId, turnId, runId, cursor, limit);
    }

    /** 返回 Step 详情。 */
    @GetMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/runs/{runId}/steps/detail/{stepId}")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public Object step(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId,
            @PathVariable String runId,
            @PathVariable String stepId) {
        return service.step(
                currentUsername(), sessionId, threadId, turnId, runId, stepId);
    }

    /** 分页列出 Run 的模型调用记录。 */
    @GetMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/runs/{runId}/model-calls/list")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public Object modelCalls(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId,
            @PathVariable String runId,
            @RequestParam(required = false) String stepId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "100") int limit) {
        return service.modelCalls(
                currentUsername(), sessionId, threadId, turnId, runId, stepId, cursor, limit);
    }

    /** 列出 Turn 待处理的人工交互。 */
    @GetMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/interactions/list")
    @PreAuthorize("@ss.hasPermi('durable:view') or @ss.hasPermi('agent:chat:send')")
    public List<?> interactions(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId) {
        return service.interactions(currentUsername(), sessionId, threadId, turnId);
    }

    /** 分页读取会话事件流快照。 */
    @GetMapping("/sessions/{sessionId}/events/list")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public Object events(
            @PathVariable String sessionId,
            @RequestParam(required = false) String threadId,
            @RequestParam(required = false) String turnId,
            @RequestParam(required = false) String runId,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "100") int limit) {
        return service.events(
                currentUsername(), sessionId, threadId, turnId, runId, cursor, limit);
    }

    /** 分页列出 Thread 检查点。 */
    @GetMapping("/sessions/{sessionId}/threads/{threadId}/checkpoints/list")
    @PreAuthorize("@ss.hasPermi('durable:view')")
    public List<?> checkpoints(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @RequestParam(defaultValue = "0") long after,
            @RequestParam(defaultValue = "100") int limit) {
        return service.checkpoints(currentUsername(), sessionId, threadId, after, limit);
    }

    /** 请求取消 Turn。 */
    @PostMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/control/cancel")
    @PreAuthorize("@ss.hasPermi('durable:control') or @ss.hasPermi('agent:chat:send')")
    public Object cancel(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId,
            @RequestBody BasicControlRequest request) {
        return service.cancel(
                currentUsername(), sessionId, threadId, turnId, request.requestId());
    }

    /** 请求暂停 Turn。 */
    @PostMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/control/pause")
    @PreAuthorize("@ss.hasPermi('durable:control') or @ss.hasPermi('agent:chat:send')")
    public Object pause(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId,
            @RequestBody BasicControlRequest request) {
        return service.pause(
                currentUsername(), sessionId, threadId, turnId, request.requestId());
    }

    /** 携带修订号恢复已暂停的 Turn。 */
    @PostMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/control/resume")
    @PreAuthorize("@ss.hasPermi('durable:control') or @ss.hasPermi('agent:chat:send')")
    public Object resume(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId,
            @RequestBody ResumeRequest request) {
        return service.resume(
                currentUsername(),
                sessionId,
                threadId,
                turnId,
                request.requestId(),
                request.expectedRevision());
    }

    /** 向运行中的 Turn 补充指导输入。 */
    @PostMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/control/steer")
    @PreAuthorize("@ss.hasPermi('durable:control') or @ss.hasPermi('agent:chat:send')")
    public Object steer(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId,
            @RequestBody TextControlRequest request) {
        return service.steer(
                currentUsername(),
                sessionId,
                threadId,
                turnId,
                request.requestId(),
                request.text());
    }

    /** 向 Turn 注入排队输入。 */
    @PostMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/control/inject")
    @PreAuthorize("@ss.hasPermi('durable:control') or @ss.hasPermi('agent:chat:send')")
    public Object inject(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId,
            @RequestBody TextControlRequest request) {
        return service.inject(
                currentUsername(),
                sessionId,
                threadId,
                turnId,
                request.requestId(),
                request.text());
    }

    /** 撤回尚未应用的注入输入。 */
    @PostMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/control/withdraw")
    @PreAuthorize("@ss.hasPermi('durable:control') or @ss.hasPermi('agent:chat:send')")
    public Object withdraw(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId,
            @RequestBody WithdrawRequest request) {
        return service.withdraw(
                currentUsername(),
                sessionId,
                threadId,
                turnId,
                request.requestId(),
                request.signalId());
    }

    /** 答复审批或自定义交互。 */
    @PostMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/control/respond")
    @PreAuthorize("@ss.hasPermi('durable:control') or @ss.hasPermi('agent:chat:send')")
    public Object respond(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId,
            @RequestBody RespondRequest request) {
        return service.respond(
                currentUsername(),
                sessionId,
                threadId,
                turnId,
                request.requestId(),
                request.interactionId(),
                request.response(),
                request.approved());
    }

    /** 提交人工工具结果。 */
    @PostMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/control/respond-tool")
    @PreAuthorize("@ss.hasPermi('durable:control') or @ss.hasPermi('agent:chat:send')")
    public Object respondTool(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId,
            @RequestBody ToolResponseRequest request) {
        return service.respondTool(
                currentUsername(),
                sessionId,
                threadId,
                turnId,
                request.requestId(),
                request.interactionId(),
                request.error(),
                request.text());
    }

    /** 交付自定义等待信号。 */
    @PostMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/control/signal")
    @PreAuthorize("@ss.hasPermi('durable:control') or @ss.hasPermi('agent:chat:send')")
    public Object signal(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId,
            @RequestBody SignalRequest request) {
        return service.signal(
                currentUsername(),
                sessionId,
                threadId,
                turnId,
                request.requestId(),
                request.key(),
                request.value());
    }

    /** 结清被取消工具的原调用结果。 */
    @PostMapping(
            "/sessions/{sessionId}/threads/{threadId}/turns/{turnId}/control/reconcile-tool")
    @PreAuthorize("@ss.hasPermi('durable:control') or @ss.hasPermi('agent:chat:send')")
    public Object reconcileTool(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @PathVariable String turnId,
            @RequestBody ReconcileToolRequest request) {
        return service.reconcileCancelledTool(
                currentUsername(),
                sessionId,
                threadId,
                turnId,
                request.requestId(),
                request.callId(),
                request.text(),
                request.evidenceRef());
    }

    /** 从检查点恢复 Thread。 */
    @PostMapping("/sessions/{sessionId}/threads/{threadId}/checkpoints/restore")
    @PreAuthorize("@ss.hasPermi('durable:checkpoint')")
    public Object restore(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @RequestBody CheckpointRequest request) {
        return service.restore(
                currentUsername(),
                sessionId,
                threadId,
                request.position(),
                request.expectedPosition(),
                request.requestId());
    }

    /** 从检查点派生新 Thread。 */
    @PostMapping("/sessions/{sessionId}/threads/{threadId}/checkpoints/fork")
    @PreAuthorize("@ss.hasPermi('durable:checkpoint')")
    public Object forkThread(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @RequestBody CheckpointRequest request) {
        return service.forkThread(
                currentUsername(),
                sessionId,
                threadId,
                request.position(),
                request.targetThreadId(),
                request.requestId());
    }

    /** 从检查点派生新会话。 */
    @PostMapping("/sessions/{sessionId}/threads/{threadId}/checkpoints/fork-session")
    @PreAuthorize("@ss.hasPermi('durable:checkpoint')")
    public Object forkSession(
            @PathVariable String sessionId,
            @PathVariable String threadId,
            @RequestBody CheckpointRequest request) {
        return service.forkSession(
                currentUsername(),
                sessionId,
                threadId,
                request.position(),
                request.targetSessionId(),
                request.requestId());
    }

    /** 将 Durable 异常映射为对应 HTTP 状态码。 */
    @ExceptionHandler(DurableException.class)
    public ResponseEntity<Map<String, String>> durableError(DurableException error) {
        HttpStatus status =
                switch (error.code()) {
                    case NOT_FOUND -> HttpStatus.NOT_FOUND;
                    case CONFLICT, FENCED -> HttpStatus.CONFLICT;
                    case INVALID -> HttpStatus.BAD_REQUEST;
                    case INCOMPATIBLE -> HttpStatus.CONFLICT;
                    case CURSOR_EXPIRED -> HttpStatus.GONE;
                    case UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
                };
        return ResponseEntity.status(status)
                .body(Map.of("error", error.code().name(), "message", error.getMessage()));
    }

    /** 获取当前登录用户名。 */
    private String currentUsername() {
        Authentication authentication =
                org.springframework.security.core.context.SecurityContextHolder.getContext()
                        .getAuthentication();
        return authentication == null ? null : authentication.getName();
    }
}

