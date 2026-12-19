package com.harness.agent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harness.agent.repository.UserRepository;
import com.harness.agent.config.HarnessProperties;
import com.harness.agent.service.KnowledgeRetriever;
import com.harness.agent.spi.TrajectoryRecord;
import com.harness.agent.spi.TrajectoryStore;
import com.harness.agent.entity.ChatSessionEntity;
import com.harness.agent.session.ChatAttachmentRef;
import com.harness.agent.service.SessionService;
import io.agentscope.durable.DurableSession;
import io.agentscope.durable.DurableTurn;
import io.agentscope.durable.DurableTypes.PublicEvent;
import io.agentscope.durable.DurableTypes.SessionKey;
import io.agentscope.durable.EventStreamOptions;
import io.agentscope.durable.EventStreamOptions.EventDeltaType;
import io.agentscope.durable.SessionStreamEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.FluxSink;
import reactor.core.scheduler.Schedulers;
import com.harness.agent.durable.DurableChatEvent;

/**
 * 把 Durable Session 的 committed 事件与可选 preview 事件转换为聊天 SSE。
 *
 * <p>提交请求和建立订阅都在 boundedElastic 上执行；事件回调只做映射，不在 Runtime
 * observer 线程上执行阻塞 I/O。</p>
 */
@Service
@ConditionalOnProperty(prefix = "harness.durable", name = "enabled", havingValue = "true")
public class DurableChatService {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(DurableChatService.class);

    /** Durable 会话服务。 */
    private final DurableSessionService sessions;
    /** 聊天会话服务。 */
    private final SessionService chatSessions;
    /** 用户数据仓库。 */
    private final UserRepository users;
    /** Harness 全局配置。 */
    private final HarnessProperties properties;
    /** 轨迹存储服务。 */
    private final TrajectoryStore trajectoryStore;
    /** 知识库检索器。 */
    private final KnowledgeRetriever knowledgeRetriever;
	/** 将结构化引用写入 Durable 聊天事件。 */
    private final ObjectMapper objectMapper;
    /** 轨迹事件序号生成器。 */
    private final AtomicLong trajectorySeq = new AtomicLong();
    /** 已跟踪 Turn 的事件订阅，按会话键管理。 */
    private final Map<String, AutoCloseable> trackedTurns = new ConcurrentHashMap<>();
    /** Turn 步骤轨迹缓存，用于终态快照。 */
    private final Map<String, TurnStepTrace> turnStepTraces = new ConcurrentHashMap<>();

    /** 注入会话、用户、轨迹与知识库依赖。 */
    public DurableChatService(
            DurableSessionService sessions,
            SessionService chatSessions,
            UserRepository users,
            HarnessProperties properties,
            TrajectoryStore trajectoryStore,
            KnowledgeRetriever knowledgeRetriever,
            ObjectMapper objectMapper) {
        this.sessions = sessions;
        this.chatSessions = chatSessions;
        this.users = users;
        this.properties = properties;
        this.trajectoryStore = trajectoryStore;
        this.knowledgeRetriever = knowledgeRetriever;
        this.objectMapper = objectMapper;
    }

    /** 开始或恢复一次 Durable 对话。 */
    public Flux<DurableChatEvent> stream(
            String message,
            String displayText,
            String sessionId,
            String username,
            java.util.List<String> images,
            java.util.List<ChatAttachmentRef> attachments,
            Long knowledgeBaseId,
            String requestId,
            String cursor) {
        String actualRequestId =
                requestId == null || requestId.isBlank()
                        ? java.util.UUID.randomUUID().toString()
                        : requestId;
        return Flux.<DurableChatEvent>create(
                        sink ->
                                start(
                                        sink,
                                        message,
                                        displayText,
                                        sessionId,
                                        username,
                                        images,
                                        attachments,
                                        knowledgeBaseId,
                                        actualRequestId,
                                        cursor),
                        FluxSink.OverflowStrategy.BUFFER)
                .subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 继续观察一个已经存在的 Turn。
     *
     * <p>用于页面刷新、跨实例审批或人工工具结果提交后重新接上同一 Turn 的事件流。
     * 这个方法不会提交新任务，只回放该 Turn 已提交的事件，并持续跟随到终态。</p>
     */
    public Flux<DurableChatEvent> follow(
            String sessionId,
            String threadId,
            String turnId,
            String username,
            String cursor) {
        return Flux.<DurableChatEvent>create(
                        sink ->
                                startFollow(
                                        sink,
                                        sessionId,
                                        threadId,
                                        turnId,
                                        username,
                                        cursor),
                        FluxSink.OverflowStrategy.BUFFER)
                .subscribeOn(Schedulers.boundedElastic());
    }

    /**
     * 在后台记录一个 Turn 的 committed 消息。
     *
     * <p>审批、人工工具结果、Signal 和恢复操作可能由另一个页面或另一个 API 实例发起，
     * 此时原聊天页不一定还连着 SSE。后台订阅保证恢复后的模型输出仍会写入轨迹，
     * 页面刷新后可以正常回显。</p>
     */
    public void trackTurn(
            String username, String sessionId, String threadId, String turnId) {
        String trackingKey = sessionId + "/" + threadId + "/" + turnId;
        if (trackedTurns.containsKey(trackingKey)) return;
        try {
            ChatSessionEntity chat = chatSessions.get(username, sessionId);
            if (chat == null) return;
            DurableSession session = sessions.open(username, chat);
            DurableTurn turn = session.getThread(threadId).getTurn(turnId);
            EventStreamOptions options =
                    EventStreamOptions.builder()
                            .deltas(
                                    EventDeltaType.MESSAGE,
                                    EventDeltaType.THINKING,
                                    EventDeltaType.TOOL_ARGUMENTS,
                                    EventDeltaType.TOOL_OUTPUT,
                                    EventDeltaType.TOOL_PROGRESS)
                            .build();
            AtomicBoolean closed = new AtomicBoolean();
            AutoCloseable[] handle = new AutoCloseable[1];
            Runnable close =
                    () -> {
                        if (!closed.compareAndSet(false, true)) return;
                        trackedTurns.remove(trackingKey, handle[0]);
                        AutoCloseable value = handle[0];
                        if (value != null) {
                            try {
                                value.close();
                            } catch (Exception error) {
                                log.debug("Failed to close Durable tracker", error);
                            }
                        }
                    };
            AutoCloseable subscription =
                    session.subscribeEvents(
                            options,
                            event -> {
                                if (closed.get()) return;
                                if (event instanceof SessionStreamEvent.Committed committed) {
                                    PublicEvent value = committed.event();
                                    if (!turnId.equals(value.turnId())) return;
                                    if (!isInputMessageCompleted(value)) {
                                        recordCommitted(value, turnId, username);
                                    }
                                    if (isTerminal(value.type())) close.run();
                                }
                            });
            handle[0] = subscription;
            AutoCloseable previous = trackedTurns.putIfAbsent(trackingKey, subscription);
            if (previous != null) {
                close.run();
                return;
            }
            if (turn.status().status().terminal()) {
                close.run();
            }
        } catch (RuntimeException error) {
            log.debug("Unable to track Durable turn {}", trackingKey, error);
        }
    }

    /** 聊天会话删除时关闭对应的 Durable Session。 */
    public void closeSession(String username, String sessionId) {
        sessions.close(username, sessionId);
    }

    /** 建立事件订阅并跟随指定 Turn 直到终态。 */
    private void startFollow(
            FluxSink<DurableChatEvent> sink,
            String sessionId,
            String threadId,
            String turnId,
            String username,
            String cursor) {
        AtomicBoolean completed = new AtomicBoolean();
        AtomicReference<AutoCloseable> subscription = new AtomicReference<>();
        Runnable finish =
                () -> {
                    if (!completed.compareAndSet(false, true)) return;
                    AutoCloseable sub = subscription.getAndSet(null);
                    if (sub != null) {
                        try {
                            sub.close();
                        } catch (Exception error) {
                            log.debug("Failed to close followed Durable subscription", error);
                        }
                    }
                    sink.complete();
                };
        sink.onCancel(() -> finish.run());
        sink.onDispose(() -> finish.run());
        try {
            ChatSessionEntity chat = chatSessions.get(username, sessionId);
            if (chat == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "会话不存在");
            }
            DurableSession session = sessions.open(username, chat);
            session.getThread(threadId).getTurn(turnId);
            emitPersistedCitations(sink, username, sessionId, threadId, turnId);
            EventStreamOptions options =
                    EventStreamOptions.builder()
                            .after(cursor)
                            .deltas(
                                    EventDeltaType.MESSAGE,
                                    EventDeltaType.THINKING,
                                    EventDeltaType.TOOL_ARGUMENTS,
                                    EventDeltaType.TOOL_OUTPUT,
                                    EventDeltaType.TOOL_PROGRESS)
                            .build();
            subscription.set(
                    session.subscribeEvents(
                            options,
                            event -> {
                                if (completed.get()) return;
                                SessionStreamEvent normalized =
                                        event instanceof SessionStreamEvent.Committed committed
                                                ? committed
                                                : event;
                                emit(sink, normalized, turnId, username, finish);
                            }));
        } catch (Exception error) {
            if (!sink.isCancelled()) sink.error(error);
            finish.run();
        }
    }

    /** 提交新 Turn 并开始流式跟随。 */
    private void start(
            FluxSink<DurableChatEvent> sink,
            String message,
            String displayText,
            String sessionId,
            String username,
            java.util.List<String> images,
            java.util.List<ChatAttachmentRef> attachments,
            Long knowledgeBaseId,
            String requestId,
            String cursor) {
        AtomicBoolean completed = new AtomicBoolean();
        AtomicReference<AutoCloseable> subscription = new AtomicReference<>();
        AtomicReference<reactor.core.Disposable> poller = new AtomicReference<>();
        AtomicReference<String> targetTurn = new AtomicReference<>();
        Deque<SessionStreamEvent> beforeTurn = new ArrayDeque<>();

        Runnable finish =
                () -> {
                    if (!completed.compareAndSet(false, true)) return;
                    AutoCloseable sub = subscription.getAndSet(null);
                    if (sub != null) {
                        try {
                            sub.close();
                        } catch (Exception error) {
                            log.debug("Failed to close Durable event subscription", error);
                        }
                    }
                    reactor.core.Disposable statusPoller = poller.getAndSet(null);
                    if (statusPoller != null) statusPoller.dispose();
                    sink.complete();
                };
        sink.onCancel(() -> finish.run());
        sink.onDispose(() -> finish.run());

        try {
            users.findByUsername(username)
                    .orElseThrow(
                            () ->
                                    new ResponseStatusException(
                                            HttpStatus.UNAUTHORIZED, "用户不存在"));
            ChatSessionEntity chat = chatSessions.get(username, sessionId);
            if (chat == null) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "会话不存在");
            }
            DurableSession session = sessions.open(username, chat);
            String threadId =
                    chat.getDurableThreadId() == null || chat.getDurableThreadId().isBlank()
                            ? session.view().primaryThreadId()
                            : chat.getDurableThreadId();
            SessionKey sessionKey = session.key();
            java.util.Map<String, Object> userData = new java.util.LinkedHashMap<>();
            userData.put("text", displayText == null ? "" : displayText);
            if (attachments != null && !attachments.isEmpty()) {
                userData.put("attachments", attachments);
            }
            trajectoryStore.appendOnce(
                    username,
                    new TrajectoryRecord(
                            trajectorySeq.incrementAndGet(),
                            System.currentTimeMillis(),
                            sessionId,
                            "user",
                            "message",
                            userData),
                    "user:" + requestId);
            EventStreamOptions options =
                    EventStreamOptions.builder()
                            .after(cursor)
                            .deltas(
                                    EventDeltaType.MESSAGE,
                                    EventDeltaType.THINKING,
                                    EventDeltaType.TOOL_ARGUMENTS,
                                    EventDeltaType.TOOL_OUTPUT,
                                    EventDeltaType.TOOL_PROGRESS)
                            .build();
            subscription.set(
                    session.subscribeEvents(
                            options,
                            event -> {
                                if (completed.get()) return;
                                SessionStreamEvent normalized =
                                        event instanceof SessionStreamEvent.Committed committed
                                                ? committed
                                                : event;
                                if (targetTurn.get() == null) {
                                    synchronized (beforeTurn) {
                                        beforeTurn.addLast(normalized);
                                    }
                                    return;
                                }
                                emit(sink, normalized, targetTurn.get(), username, finish);
                            }));
            KnowledgeRetriever.Retrieval retrieval =
                    knowledgeRetriever.retrieve(username, knowledgeBaseId, message);
            String contextualMessage =
                    withKnowledgeContext(message, retrieval.context());
            DurableTurn turn =
                    sessions.submit(
                            session, threadId, requestId, contextualMessage, images);
            targetTurn.set(turn.turnId());
            recordCitations(username, sessionId, turn.turnId(), retrieval.citations());
            if (!retrieval.citations().isEmpty()) {
                sink.next(
                        citationsEvent(
                                turn.turnId(),
                                turn.threadKey().threadId(),
                                objectMapper.valueToTree(retrieval.citations())));
            }
            chatSessions.updateDurableTurn(
                    username, sessionId, turn.threadKey().threadId(), turn.turnId());
            synchronized (beforeTurn) {
                while (!beforeTurn.isEmpty()) {
                    emit(sink, beforeTurn.removeFirst(), targetTurn.get(), username, finish);
                }
            }
            poller.set(
                    Schedulers.boundedElastic()
                            .schedulePeriodically(
                                    () -> {
                                        if (completed.get()) return;
                                        try {
                                            if (turn.status().status().terminal()) {
                                                finish.run();
                                            }
                                        } catch (RuntimeException error) {
                                            log.debug("Unable to poll Durable turn status", error);
                                        }
                                    },
                                    Math.max(100, properties.getDurable().getPollMillis()),
                                    Math.max(100, properties.getDurable().getPollMillis()),
                                    java.util.concurrent.TimeUnit.MILLISECONDS));
            log.info(
                    "Durable turn submitted: session={}, requestId={}, turnId={}",
                    sessionKey,
                    requestId,
                    turn.turnId());
        } catch (Exception error) {
            if (sink.isCancelled()) return;
            sink.error(error);
            finish.run();
        }
    }

    /** 将结构化引用与 Turn 关联持久化，页面刷新后仍可回显。 */
    private void recordCitations(
            String username,
            String sessionId,
            String turnId,
            List<KnowledgeRetriever.Citation> citations) {
        if (citations == null || citations.isEmpty()) return;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("turnId", turnId);
        data.put("citations", citations);
        trajectoryStore.appendOnce(
                username,
                new TrajectoryRecord(
                        trajectorySeq.incrementAndGet(),
                        System.currentTimeMillis(),
                        sessionId,
                        "assistant",
                        "citations",
                        data),
                "assistant-citations:" + turnId);
    }

    /** 重新接流时先回放已持久化的引用事件。 */
    private void emitPersistedCitations(
            FluxSink<DurableChatEvent> sink,
            String username,
            String sessionId,
            String threadId,
            String turnId) {
        for (TrajectoryRecord record : trajectoryStore.list(username, sessionId)) {
            if (!"assistant".equals(record.getSource()) || !"citations".equals(record.getType())) continue;
            Map<String, Object> data = record.getData();
            if (data == null || !turnId.equals(String.valueOf(data.get("turnId")))) continue;
            Object citations = data.get("citations");
            if (citations == null) return;
            sink.next(
                    citationsEvent(
                            turnId, threadId, objectMapper.valueToTree(citations)));
            return;
        }
    }

    /** 构造不进入 Durable 事件日志的附加引用提示事件。 */
    private static DurableChatEvent citationsEvent(
            String turnId, String threadId, JsonNode content) {
        return new DurableChatEvent(
                "KNOWLEDGE_CITATIONS",
                null,
                null,
                turnId,
                threadId,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                content,
                null,
                null,
                System.currentTimeMillis());
    }

    /** 将 Session 事件映射为聊天 SSE 事件。 */
    private void emit(
            FluxSink<DurableChatEvent> sink,
            SessionStreamEvent event,
            String turnId,
            String ownerUsername,
            Runnable finish) {
        if (sink.isCancelled() || turnId == null) return;
        if (event instanceof SessionStreamEvent.Committed committed) {
            PublicEvent value = committed.event();
            if (!turnId.equals(value.turnId())) return;
            if (isInputMessageCompleted(value)) return;
            DurableChatEvent mapped = fromPublic(value);
            recordCommitted(value, turnId, ownerUsername);
            sink.next(mapped);
            if (isTerminal(value.type())) finish.run();
        } else if (event instanceof SessionStreamEvent.EventDelta delta) {
            if (!turnId.equals(delta.turnId())) return;
            sink.next(
                    new DurableChatEvent(
                            delta.deltaType() == EventDeltaType.THINKING
                                    ? "THINKING_DELTA"
                                    : delta.deltaType() == EventDeltaType.MESSAGE
                                            ? "MESSAGE_DELTA"
                                            : delta.deltaType() == EventDeltaType.TOOL_ARGUMENTS
                                                    ? "TOOL_ARGUMENTS_DELTA"
                                                    : "TOOL_OUTPUT_DELTA",
                            delta.eventId(),
                            null,
                            delta.turnId(),
                            delta.threadId(),
                            delta.data().path("messageId").asText(null),
                            delta.blockId(),
                            delta.data().path("toolCallId").asText(null),
                            null,
                            null,
                            null,
                            delta.data().path("text").asText(null),
                            delta.data().path("arguments"),
                            null,
                            null,
                            null,
                            null));
        } else if (event instanceof SessionStreamEvent.PreviewStarted started) {
            if (!turnId.equals(started.turnId())) return;
            sink.next(
                    new DurableChatEvent(
                            "MESSAGE_STARTED",
                            started.eventId(),
                            null,
                            started.turnId(),
                            started.threadId(),
                            started.data().path("messageId").asText(null),
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null));
        }
    }

    /** 记录已提交事件，终态时持久化 Turn 快照。 */
    private void recordCommitted(PublicEvent event, String turnId, String ownerUsername) {
        recordStepEvent(event, turnId, ownerUsername);
        if (isTerminal(event.type())) {
            persistTurnSnapshot(event, turnId, ownerUsername);
        }
    }

    /** 判断事件是否为输入消息完成事件。 */
    private static boolean isInputMessageCompleted(PublicEvent event) {
        return "message.completed".equals(event.type())
                && event.data().path("messageId").asText("").startsWith("input:");
    }

    /** 将公开事件转换为前端聊天事件结构。 */
    private DurableChatEvent fromPublic(PublicEvent event) {
        JsonNode data = event.data();
        String type =
                switch (event.type()) {
                    case "message.completed" -> "MESSAGE_COMPLETED";
                    case "turn.succeeded" -> "TURN_SUCCEEDED";
                    case "turn.failed" -> "TURN_FAILED";
                    case "turn.cancelled" -> "TURN_CANCELLED";
                    case "turn.queued" -> "TURN_QUEUED";
                    case "turn.started" -> "TURN_STARTED";
                    case "tool.call.updated" -> "TOOL_UPDATED";
                    case "model.call.started" -> "MODEL_CALL_START";
                    case "model.call.ended" -> "MODEL_CALL_END";
                    case "artifact.published" -> "ARTIFACT_PUBLISHED";
                    default -> event.type().toUpperCase(java.util.Locale.ROOT);
                };
        String text = data.path("text").asText(null);
        if (text == null && data.has("message")) {
            JsonNode content = data.path("message").path("content");
            if (content.isArray() && !content.isEmpty()) {
                text = content.get(0).path("text").asText(null);
            }
        }
        return new DurableChatEvent(
                type,
                event.eventId(),
                event.cursor(),
                event.turnId(),
                event.threadId(),
                data.path("messageId").asText(null),
                data.path("blockId").asText(null),
                data.path("callId").asText(null),
                data.path("name").asText(null),
                data.path("status").asText(null),
                text,
                data.path("delta").asText(null),
                data.path("arguments"),
                data.path("content"),
                data.has("usage") ? data.path("usage") : data.path("output"),
                data.path("error").asText(null),
                event.occurredAt());
    }

    /** 判断事件类型是否为 Turn 终态。 */
    private static boolean isTerminal(String type) {
        return "turn.succeeded".equals(type)
                || "turn.failed".equals(type)
                || "turn.cancelled".equals(type);
    }

    /** 收集工具与模型调用事件到步骤轨迹。 */
    private void recordStepEvent(
            PublicEvent event, String turnId, String ownerUsername) {
        String type = event.type();
        if (!"tool.call.updated".equals(type)
                && !"model.call.started".equals(type)
                && !"model.call.ended".equals(type)
                && !"model.request.usage".equals(type)
                && !"message.completed".equals(type)) {
            return;
        }
        String key = ownerUsername + ":" + turnId;
        turnStepTraces
                .computeIfAbsent(key, ignored -> new TurnStepTrace())
                .accept(event);
    }

    /** Turn 终态时持久化消息与步骤快照。 */
    private void persistTurnSnapshot(
            PublicEvent event, String turnId, String ownerUsername) {
        TurnStepTrace trace = turnStepTraces.remove(ownerUsername + ":" + turnId);
        if (trace == null) return;
        List<Map<String, Object>> steps = trace.steps();
        List<Map<String, Object>> timeline = trace.timeline(trace.lastText, trace.lastMessageId);
        if (steps.isEmpty() && trace.lastText.isBlank() && trace.lastThinking.isBlank()) {
            return;
        }
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("turnId", turnId);
        value.put("messageId", trace.lastMessageId);
        value.put("text", trace.lastText);
        // 思考以时间线条目保存，供历史回看；最终回答仍由正文单独展示。
        value.put("steps", steps);
        if (!timeline.isEmpty()) value.put("timeline", timeline);
        trajectoryStore.appendOnce(
                ownerUsername,
                new TrajectoryRecord(
                        trajectorySeq.incrementAndGet(),
                        event.occurredAt(),
                        event.session().sessionId(),
                        "assistant",
                        "turn",
                        value),
                "assistant-turn:" + turnId);
    }

    static final class TurnStepTrace {
        private final Map<String, Map<String, Object>> steps = new LinkedHashMap<>();
        /** 按 committed 事件顺序保存的思考、过程文本与工具调用时间线。 */
        private final List<Map<String, Object>> timeline = new ArrayList<>();
        private final Map<String, Map<String, Object>> timelineIndex = new LinkedHashMap<>();
        private String lastText = "";
        private String lastThinking = "";
        private String lastMessageId = "";
		private long timelineSequence = 0;

        void accept(PublicEvent event) {
            JsonNode data = event.data();
            long order = sequence(event.sequence());
            switch (event.type()) {
                case "tool.call.updated" -> {
                    String callId = data.path("callId").asText("");
                    if (callId.isBlank()) return;
                    Map<String, Object> step =
                            steps.computeIfAbsent(
                                    "tool:" + callId,
                                    ignored -> {
                                        Map<String, Object> created = new LinkedHashMap<>();
                                        created.put("kind", "tool");
                                        created.put("toolCallId", callId);
                                        return created;
                                    });
                    step.put("order", order);
                    String name = data.path("name").asText("");
                    if (!name.isBlank()) step.put("toolName", name);
                    JsonNode arguments = data.path("arguments");
                    if (!arguments.isMissingNode() && !arguments.isNull()) {
                        step.put(
                                "args",
                                arguments.isTextual()
                                        ? arguments.asText()
                                        : arguments.toString());
                    }
                    String status = toolStatus(data.path("status").asText(""));
                    if (!status.isBlank()) step.put("status", status);
                    String content = contentText(data.path("content"));
                    if (!content.isBlank()) step.put("result", content);
                    timelineTool(callId, name, step);
                }
                case "model.call.started" -> {
                    String modelCallId = data.path("modelCallId").asText("");
                    if (modelCallId.isBlank()) return;
                    Map<String, Object> step =
                            steps.computeIfAbsent(
                                    "model:" + modelCallId,
                                    ignored -> {
                                        Map<String, Object> created = new LinkedHashMap<>();
                                        created.put("kind", "model");
                                        created.put("status", "running");
                                        return created;
                                    });
                    step.put("order", order);
                }
                case "model.call.ended" -> {
                    String modelCallId = data.path("modelCallId").asText("");
                    Map<String, Object> step = steps.get("model:" + modelCallId);
                    if (step != null) {
                        String status = data.path("status").asText("");
                        step.put(
                                "status",
                                "COMPLETED".equalsIgnoreCase(status) ? "done" : "error");
                    }
                }
                case "model.request.usage" -> {
                    String modelCallId = data.path("modelCallId").asText("");
                    Map<String, Object> step = steps.get("model:" + modelCallId);
                    if (step == null) return;
                    JsonNode usage = data.path("usage");
                    long input = usage.path("inputTokens").asLong(0);
                    long output = usage.path("outputTokens").asLong(0);
                    if (input > 0 || output > 0) step.put("note", input + " → " + output + " tokens");
                }
                case "message.completed" -> {
                    String messageId = data.path("messageId").asText("");
                    if (messageId.startsWith("input:")) return;
                    String text = data.path("text").asText("");
                    if (text.isBlank()) {
                        text = contentText(data.path("message").path("content"));
                    }
                    String thinking = thinkingText(data.path("message").path("thinking"));
                    if (!thinking.isBlank()) {
                        timelineText(
                                "thinking:" + messageId + ":" + timelineSequence,
                                "thinking",
                                thinking,
                                messageId);
                    }
                    if (!text.isBlank()) {
                        timelineText("text:" + messageId + ":" + timelineSequence, "text", text, messageId);
                    }
                    if (!text.isBlank() || !thinking.isBlank()) {
                        if (!text.isBlank()) lastText = text;
                        if (!thinking.isBlank()) lastThinking = thinking;
                        lastMessageId = messageId;
                    }
                }
                default -> {}
            }
        }

        private List<Map<String, Object>> steps() {
            List<Map<String, Object>> ordered =
                    steps.values().stream()
                            .sorted(
                                    Comparator.comparingLong(
                                            value ->
                                                    ((Number)
                                                                    value.getOrDefault(
                                                                            "order", 0L))
                                                            .longValue()))
                            .limit(200)
                            .toList();
            List<Map<String, Object>> result = new ArrayList<>(ordered.size());
            int index = 1;
            for (Map<String, Object> source : ordered) {
                Map<String, Object> copy = new LinkedHashMap<>(source);
                copy.remove("order");
                copy.put("id", index++);
                copy.putIfAbsent("status", "done");
                result.add(copy);
            }
            return result;
        }

        /** 向时间线追加不可变的文本片段；思考块和过程说明都按模型真实输出顺序保存。 */
        private void timelineText(
                String key, String kind, String text, String messageId) {
            if (timelineIndex.containsKey(key)) return;
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", key);
            entry.put("kind", kind);
            entry.put("text", text);
            entry.put("status", "done");
            entry.put("order", ++timelineSequence);
            entry.put("messageId", messageId);
            timeline.add(entry);
            timelineIndex.put(key, entry);
        }

        /** 工具状态更新复用同一时间线节点，保留工具首次出现的位置。 */
        private void timelineTool(
                String callId,
                String toolName,
                Map<String, Object> step) {
            String key = "tool:" + callId;
            Map<String, Object> entry = timelineIndex.get(key);
            if (entry == null) {
                entry = new LinkedHashMap<>();
                entry.put("id", key);
                entry.put("kind", "tool");
                entry.put("toolCallId", callId);
                entry.put("order", ++timelineSequence);
                timeline.add(entry);
                timelineIndex.put(key, entry);
            }
            if (toolName != null && !toolName.isBlank()) entry.put("toolName", toolName);
            for (String field : List.of("args", "result", "status")) {
                Object value = step.get(field);
                if (value != null) entry.put(field, value);
            }
        }

        /** 输出历史时间线，并移除已经单独展示的最终回答文本。 */
        List<Map<String, Object>> timeline(
                String finalText, String finalMessageId) {
            List<Map<String, Object>> result = new ArrayList<>();
            int index = 1;
            for (Map<String, Object> source : timeline) {
                boolean finalAnswer =
                        "text".equals(source.get("kind"))
                                && finalMessageId.equals(source.get("messageId"))
                                && finalText.equals(source.get("text"));
                if (finalAnswer) continue;
                Map<String, Object> copy = new LinkedHashMap<>(source);
                copy.remove("order");
                copy.remove("messageId");
                copy.put("id", index++);
                result.add(copy);
            }
            return result;
        }

        private static long sequence(String value) {
            try {
                return Long.parseLong(value);
            } catch (Exception ignored) {
                return 0L;
            }
        }

        private static String toolStatus(String status) {
            return switch (status) {
                case "SUCCEEDED" -> "done";
                case "FAILED", "DENIED", "CANCELLED", "UNKNOWN" -> "error";
                case "REQUESTED", "RUNNING", "WAITING" -> "running";
                default -> "";
            };
        }

        private static String contentText(JsonNode content) {
            if (content == null || content.isMissingNode() || content.isNull()) return "";
            if (content.isTextual()) return content.asText();
            if (content.isArray()) {
                StringBuilder text = new StringBuilder();
                for (JsonNode item : content) {
                    String value = item.path("text").asText("");
                    if (value.isBlank()) continue;
                    if (!text.isEmpty()) text.append('\n');
                    text.append(value);
                }
                return text.toString();
            }
            return content.toString();
        }

        private static String thinkingText(JsonNode thinking) {
            if (thinking == null || !thinking.isArray()) return "";
            StringBuilder value = new StringBuilder();
            for (JsonNode item : thinking) {
                String text = item.asText("");
                if (text.isBlank()) continue;
                if (!value.isEmpty()) value.append('\n');
                value.append(text);
            }
            return value.toString();
        }
    }

    /** 将知识库检索结果拼接到用户问题后。 */
    private static String withKnowledgeContext(String message, String context) {
        if (context == null || context.isBlank()) return message;
        String question = message == null ? "" : message;
        return question
                + "\n\n"
                + context
                + "\n请直接回答上方的用户问题；引用知识库内容时标注来源文件名。";
    }
}

