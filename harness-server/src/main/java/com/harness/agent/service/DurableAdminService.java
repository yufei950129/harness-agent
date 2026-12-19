package com.harness.agent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.harness.agent.auth.LoginUser;
import com.harness.agent.config.HarnessProperties;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolResultState;
import io.agentscope.durable.DurableMessages;
import io.agentscope.durable.DurableMessages.ToolResponse;
import io.agentscope.durable.DurableRuntime;
import io.agentscope.durable.DurableSession;
import io.agentscope.durable.DurableThread;
import io.agentscope.durable.DurableTurn;
import io.agentscope.durable.DurableTypes.CheckpointMetadata;
import io.agentscope.durable.DurableTypes.CommandReceipt;
import io.agentscope.durable.DurableTypes.CommitReceipt;
import io.agentscope.durable.DurableTypes.EventFilter;
import io.agentscope.durable.DurableTypes.EventPage;
import io.agentscope.durable.DurableTypes.Interaction;
import io.agentscope.durable.DurableTypes.ModelCallPage;
import io.agentscope.durable.DurableTypes.RunPage;
import io.agentscope.durable.DurableTypes.RunView;
import io.agentscope.durable.DurableTypes.SessionKey;
import io.agentscope.durable.DurableTypes.SessionPage;
import io.agentscope.durable.DurableTypes.SessionView;
import io.agentscope.durable.DurableTypes.Snapshot;
import io.agentscope.durable.DurableTypes.StepPage;
import io.agentscope.durable.DurableTypes.StepView;
import io.agentscope.durable.DurableTypes.ThreadKey;
import io.agentscope.durable.DurableTypes.ThreadPage;
import io.agentscope.durable.DurableTypes.ThreadView;
import io.agentscope.durable.DurableTypes.TurnPage;
import io.agentscope.durable.DurableTypes.TurnProgress;
import io.agentscope.durable.DurableTypes.TurnView;
import io.agentscope.durable.DurableTypes.WaitCondition;
import io.agentscope.durable.agentscope.NativeToolReconciliation;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** 面向运维页面的 Durable 查询、控制和检查点入口。 */
@Service
@ConditionalOnProperty(prefix = "harness.durable", name = "enabled", havingValue = "true")
public class DurableAdminService {

    /** Durable 运行时入口。 */
    private final DurableRuntime runtime;
    /** Harness 全局配置。 */
    private final HarnessProperties properties;
    /** Durable 聊天服务提供方（未启用时为空）。 */
    private final ObjectProvider<DurableChatService> durableChatService;

    /** 注入运行时、配置与聊天服务依赖。 */
    public DurableAdminService(
            DurableRuntime runtime,
            HarnessProperties properties,
            ObjectProvider<DurableChatService> durableChatService) {
        this.runtime = runtime;
        this.properties = properties;
        this.durableChatService = durableChatService;
    }

    /** 返回运行时能力描述。 */
    public JsonNode capabilities() {
        return runtime.capabilities();
    }

    /** 分页列出会话；非管理员仅返回自己拥有的会话。 */
    public SessionPage listSessions(String username, String cursor, int limit) {
        SessionPage page =
                runtime.listSessions(
                        properties.getDurable().getNamespace(), cursor, safeLimit(limit));
        if (isAdmin()) {
            return page;
        }
        return new SessionPage(
                page.items().stream()
                        .filter(view -> username.equals(owner(view)))
                        .toList(),
                page.cursor());
    }

    /** 返回会话视图，校验归属。 */
    public SessionView session(String username, String sessionId) {
        return requireSession(username, sessionId).view();
    }

    /** 返回会话聚合快照。 */
    public Snapshot sessionSnapshot(String username, String sessionId) {
        return requireSession(username, sessionId).snapshot();
    }

    /** 关闭会话并返回最终视图。 */
    public SessionView closeSession(String username, String sessionId) {
        return requireSession(username, sessionId).close();
    }

    /** 分页列出会话下的 Thread。 */
    public ThreadPage threads(String username, String sessionId, String cursor, int limit) {
        return requireSession(username, sessionId).listThreads(cursor, safeLimit(limit));
    }

    /** 返回 Thread 视图。 */
    public ThreadView thread(
            String username, String sessionId, String threadId) {
        return requireThread(username, sessionId, threadId).view();
    }

    /** 使用冻结定义版本创建子 Thread。 */
    public ThreadView createThread(
            String username, String sessionId, String threadId) {
        if (threadId == null || !threadId.matches("[A-Za-z0-9._-]{1,64}")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "threadId 仅支持字母、数字、点、下划线和短横线");
        }
        DurableSession session = requireSession(username, sessionId);
        String definition = definitionVersion(session.view());
        if (definition == null || definition.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Durable Session 缺少冻结定义版本");
        }
        return session.createThread(threadId, "harness:" + definition).view();
    }

    /** 关闭 Thread。 */
    public ThreadView closeThread(
            String username, String sessionId, String threadId) {
        return requireThread(username, sessionId, threadId).close();
    }

    /** 分页列出 Thread 下的 Turn。 */
    public TurnPage turns(
            String username,
            String sessionId,
            String threadId,
            String cursor,
            int limit) {
        return requireThread(username, sessionId, threadId).listTurns(cursor, safeLimit(limit));
    }

    /** 提交新 Turn 并返回身份回执。 */
    public Object submit(
            String username,
            String sessionId,
            String threadId,
            String requestId,
            String text) {
        if (text == null || text.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "任务内容不能为空");
        }
        DurableTurn turn =
                requireThread(username, sessionId, threadId)
                        .submit(requestId, DurableMessages.Input.text(text));
        return java.util.Map.of(
                "sessionId", sessionId,
                "threadId", threadId,
                "turnId", turn.turnId(),
                "requestId", requestId);
    }

    /** 分页读取 Thread 公开历史。 */
    public Object history(
            String username,
            String sessionId,
            String threadId,
            String cursor,
            int limit) {
        return requireThread(username, sessionId, threadId)
                .history(cursor, safeLimit(limit));
    }

    /** 返回 Turn 状态视图。 */
    public TurnView turn(
            String username, String sessionId, String threadId, String turnId) {
        return requireTurn(username, sessionId, threadId, turnId).status();
    }

    /** 返回 Turn 进度与等待条件。 */
    public TurnProgress turnProgress(
            String username, String sessionId, String threadId, String turnId) {
        return requireTurn(username, sessionId, threadId, turnId).progress();
    }

    /** 分页列出 Turn 下的 Run。 */
    public RunPage runs(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String cursor,
            int limit) {
        return requireTurn(username, sessionId, threadId, turnId)
                .listRuns(cursor, safeLimit(limit));
    }

    /** 返回 Run 视图。 */
    public RunView run(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String runId) {
        return requireTurn(username, sessionId, threadId, turnId).getRun(runId);
    }

    /** 分页列出 Run 下的 Step。 */
    public StepPage steps(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String runId,
            String cursor,
            int limit) {
        return requireTurn(username, sessionId, threadId, turnId)
                .listSteps(runId, cursor, safeLimit(limit));
    }

    /** 返回 Step 视图。 */
    public StepView step(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String runId,
            String stepId) {
        return requireTurn(username, sessionId, threadId, turnId).getStep(runId, stepId);
    }

    /** 分页列出 Run 的模型调用。 */
    public ModelCallPage modelCalls(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String runId,
            String stepId,
            String cursor,
            int limit) {
        return requireTurn(username, sessionId, threadId, turnId)
                .listModelCalls(runId, stepId, cursor, safeLimit(limit));
    }

    /** 返回 Turn 待处理交互列表。 */
    public List<Interaction> interactions(
            String username, String sessionId, String threadId, String turnId) {
        return requireTurn(username, sessionId, threadId, turnId).pendingInteractions();
    }

    /** 按 Thread、Turn、Run 过滤分页读取事件。 */
    public EventPage events(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String runId,
            String cursor,
            int limit) {
        DurableSession session = requireSession(username, sessionId);
        EventFilter filter = new EventFilter(threadId, turnId, runId);
        return session.listEvents(filter, cursor, safeLimit(limit));
    }

    /** 分页列出 Thread 检查点。 */
    public List<CheckpointMetadata> checkpoints(
            String username, String sessionId, String threadId, long after, int limit) {
        return requireThread(username, sessionId, threadId)
                .checkpoints(after, safeLimit(limit));
    }

    /** 请求取消 Turn。 */
    public CommandReceipt cancel(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String requestId) {
        return requireTurn(username, sessionId, threadId, turnId).cancel(requestId);
    }

    /** 请求暂停 Turn。 */
    public CommandReceipt pause(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String requestId) {
        return requireTurn(username, sessionId, threadId, turnId).pause(requestId);
    }

    /** 携带修订号恢复 Turn 并登记聊天跟踪。 */
    public CommandReceipt resume(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String requestId,
            long expectedRevision) {
        return trackTurn(
                username,
                sessionId,
                threadId,
                turnId,
                requireTurn(username, sessionId, threadId, turnId)
                        .resume(requestId, expectedRevision));
    }

    /** 向运行中的 Turn 补充指导并登记聊天跟踪。 */
    public CommandReceipt steer(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String requestId,
            String text) {
        return trackTurn(
                username,
                sessionId,
                threadId,
                turnId,
                requireTurn(username, sessionId, threadId, turnId).steer(requestId, text));
    }

    /** 注入排队输入并登记聊天跟踪。 */
    public CommandReceipt inject(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String requestId,
            String text) {
        return trackTurn(
                username,
                sessionId,
                threadId,
                turnId,
                requireTurn(username, sessionId, threadId, turnId)
                        .inject(requestId, DurableMessages.Input.text(text)));
    }

    /** 撤回尚未应用的注入输入。 */
    public CommandReceipt withdraw(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String requestId,
            String signalId) {
        return requireTurn(username, sessionId, threadId, turnId)
                .withdraw(requestId, signalId);
    }

    /** 答复审批布尔值或自定义交互响应。 */
    public CommandReceipt respond(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String requestId,
            String interactionId,
            JsonNode response,
            Boolean approved) {
        DurableTurn turn = requireTurn(username, sessionId, threadId, turnId);
        if (approved != null) {
            return trackTurn(
                    username,
                    sessionId,
                    threadId,
                    turnId,
                    turn.respond(requestId, interactionId, approved));
        }
        if (response == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "response 与 approved 至少提供一个");
        }
        return trackTurn(
                username,
                sessionId,
                threadId,
                turnId,
                turn.respond(requestId, interactionId, response));
    }

    /** 提交人工工具结果。 */
    public CommandReceipt respondTool(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String requestId,
            String interactionId,
            boolean error,
            String text) {
        List<DurableMessages.Content> content =
                text == null || text.isBlank()
                        ? List.of()
                        : List.of(new DurableMessages.Text(text));
        return trackTurn(
                username,
                sessionId,
                threadId,
                turnId,
                requireTurn(username, sessionId, threadId, turnId)
                        .respondTool(
                                requestId,
                                interactionId,
                                new ToolResponse(error, content)));
    }

    /** 交付自定义等待信号。 */
    public CommandReceipt signal(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String requestId,
            String key,
            JsonNode value) {
        if (key == null || key.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Signal key 不能为空");
        }
        return trackTurn(
                username,
                sessionId,
                threadId,
                turnId,
                requireTurn(username, sessionId, threadId, turnId)
                        .signal(requestId, key, value));
    }

    /**
     * 结清取消过程中无法确认结果的原生工具调用。
     *
     * <p>只接受已经请求取消、且正在等待 native-tool-reconciliation 的 Turn。
     * 核实结果会以错误终态写回原调用，框架不会重新执行该工具。</p>
     */
    public Map<String, Object> reconcileCancelledTool(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            String requestId,
            String callId,
            String text,
            String evidenceRef) {
        if (requestId == null || requestId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "requestId 不能为空");
        }
        if (callId == null || callId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "callId 不能为空");
        }
        DurableTurn turn = requireTurn(username, sessionId, threadId, turnId);
        TurnView view = turn.status();
        if (!view.cancellationRequested()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "只有已请求取消的 Turn 可以强制结清未知工具");
        }
        if (view.waiting() == null
                || !WaitCondition.NATIVE_TOOL_RECONCILIATION.equals(view.waiting().key())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Turn 当前不等待原生工具结果核实");
        }
        if (!view.waiting().targets().contains(callId)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "callId 不在当前待核实的工具调用中");
        }
        String toolName = toolName(turn, callId);
        String resultText =
                text == null || text.isBlank()
                        ? "执行实例已丢失，原工具结果无法确认；按用户取消结清，未重新执行。"
                        : text;
        String evidence =
                evidenceRef == null || evidenceRef.isBlank()
                        ? "operator-cancel:" + username + ":" + turnId + ":" + callId
                        : evidenceRef;
        ToolResultBlock result =
                ToolResultBlock.text(resultText)
                        .withIdAndName(callId, toolName)
                        .withState(ToolResultState.ERROR);
        new NativeToolReconciliation(requestId, evidence, List.of(result))
                .submit(
                        runtime.backend(),
                        new ThreadKey(
                                new SessionKey(
                                        properties.getDurable().getNamespace(), sessionId),
                                threadId),
                        turnId);
        DurableChatService chat = durableChatService.getIfAvailable();
        if (chat != null) chat.trackTurn(username, sessionId, threadId, turnId);
        return Map.of(
                "status", "accepted",
                "callId", callId,
                "toolName", toolName,
                "evidenceRef", evidence);
    }

    /** 从检查点恢复 Thread。 */
    public CommitReceipt restore(
            String username,
            String sessionId,
            String threadId,
            long position,
            long expectedPosition,
            String requestId) {
        return requireThread(username, sessionId, threadId)
                .restore(position, expectedPosition, requestId);
    }

    /** 从检查点派生新 Thread。 */
    public ThreadView forkThread(
            String username,
            String sessionId,
            String threadId,
            long position,
            String targetThreadId,
            String requestId) {
        DurableSession session = requireSession(username, sessionId);
        DurableThread source = requireThread(username, sessionId, threadId);
        ThreadKey target = new ThreadKey(session.key(), targetThreadId);
        DurableThread created = source.fork(position, target, requestId);
        return created.view();
    }

    /** 从检查点派生新会话。 */
    public SessionView forkSession(
            String username,
            String sessionId,
            String threadId,
            long position,
            String targetSessionId,
            String requestId) {
        DurableSession sourceSession = requireSession(username, sessionId);
        DurableThread source = requireThread(username, sessionId, threadId);
        SessionKey target =
                new SessionKey(
                        sourceSession.key().namespace(), targetSessionId);
        return source.forkSession(position, target, requestId).view();
    }

    /** 校验会话归属并返回会话句柄。 */
    private DurableSession requireSession(String username, String sessionId) {
        SessionKey key =
                new SessionKey(properties.getDurable().getNamespace(), sessionId);
        DurableSession session = runtime.getSession(key);
        SessionView view = session.view();
        if (!isAdmin() && !username.equals(owner(view))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Durable Session 不存在");
        }
        return session;
    }

    /** 控制受理后登记聊天跟踪，保持前端事件订阅。 */
    private CommandReceipt trackTurn(
            String username,
            String sessionId,
            String threadId,
            String turnId,
            CommandReceipt receipt) {
        DurableChatService chat = durableChatService.getIfAvailable();
        if (chat != null) {
            chat.trackTurn(username, sessionId, threadId, turnId);
        }
        return receipt;
    }

    /** 从事件流中回溯工具调用名称。 */
    private static String toolName(DurableTurn turn, String callId) {
        EventPage events = turn.listEvents(null, 200);
        String name = "unknown";
        for (var event : events.events()) {
            if (!"tool.call.updated".equals(event.type())) continue;
            JsonNode data = event.data();
            if (callId.equals(data.path("callId").asText())
                    && !data.path("name").asText("").isBlank()) {
                name = data.path("name").asText();
            }
        }
        return name;
    }

    /** 校验并返回 Thread 句柄。 */
    private DurableThread requireThread(
            String username, String sessionId, String threadId) {
        return requireSession(username, sessionId).getThread(threadId);
    }

    /** 校验并返回 Turn 句柄。 */
    private DurableTurn requireTurn(
            String username, String sessionId, String threadId, String turnId) {
        return requireThread(username, sessionId, threadId).getTurn(turnId);
    }

    /** 读取会话归属用户名。 */
    private static String owner(SessionView view) {
        return view.metadata().path("username").asText("");
    }

    /** 读取会话冻结的定义版本。 */
    private static String definitionVersion(SessionView view) {
        return view.metadata().path(DurableSessionService.METADATA_DEFINITION_VERSION).asText("");
    }

    /** 限制分页大小在 1 到 200 之间。 */
    private static int safeLimit(int limit) {
        return Math.max(1, Math.min(200, limit));
    }

    /** 判断当前用户是否管理员。 */
    private boolean isAdmin() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();
        return authentication != null
                && authentication.getPrincipal() instanceof LoginUser user
                && user.getRoles().contains("admin");
    }
}
