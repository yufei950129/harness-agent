package com.harness.agent.controller;

import com.harness.agent.service.HarnessService;
import com.harness.agent.service.ChatGroupService;
import com.harness.agent.durable.DurableChatEvent;
import com.harness.agent.service.DurableChatService;
import com.harness.agent.spi.FileChange;
import com.harness.agent.spi.HarnessMode;
import com.harness.agent.spi.TrajectoryRecord;
import com.harness.agent.spi.WorkspacePermission;
import com.harness.agent.service.SessionService;
import com.harness.agent.session.SessionInfo;
import com.harness.agent.session.SessionMeta;
import com.harness.agent.entity.ChatSessionEntity;
import com.harness.agent.session.ChatAttachmentRef;
import com.harness.agent.service.AttachmentService;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.event.RequireUserConfirmEvent;
import io.agentscope.core.event.TextBlockDeltaEvent;
import io.agentscope.core.event.TextBlockEndEvent;
import io.agentscope.core.event.TextBlockStartEvent;
import io.agentscope.core.event.ToolCallDeltaEvent;
import io.agentscope.core.event.ToolCallEndEvent;
import io.agentscope.core.event.ToolCallStartEvent;
import io.agentscope.core.event.ToolResultDataDeltaEvent;
import io.agentscope.core.event.ToolResultEndEvent;
import io.agentscope.core.event.ToolResultStartEvent;
import io.agentscope.core.event.ToolResultTextDeltaEvent;
import io.agentscope.extensions.model.openai.exception.AuthenticationException;
import io.agentscope.extensions.model.openai.exception.BadRequestException;
import io.agentscope.extensions.model.openai.exception.RateLimitException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.beans.factory.ObjectProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Flux;

@RestController
@RequestMapping("/api")
/** Agent 会话和流式接口控制器。 */
public class AgentController {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(AgentController.class);

    /** Agent 会话服务。 */
    private final HarnessService service;
    /** 会话元数据服务。 */
    private final SessionService sessionService;
    /** 对话分组服务。 */
    private final ChatGroupService chatGroupService;
    /** 聊天附件服务。 */
    private final AttachmentService attachmentService;
    /** Durable 聊天服务提供方（未启用时为空）。 */
    private final ObjectProvider<DurableChatService> durableChatService;

    /** 注入会话、分组、附件与 Durable 服务依赖。 */
    public AgentController(
            HarnessService service,
            SessionService sessionService,
            ChatGroupService chatGroupService,
            AttachmentService attachmentService,
            ObjectProvider<DurableChatService> durableChatService) {
        this.service = service;
        this.sessionService = sessionService;
        this.chatGroupService = chatGroupService;
        this.attachmentService = attachmentService;
        this.durableChatService = durableChatService;
    }

    /** 聊天请求体。 */
    record ChatRequest(
            String message,
            String displayText,
            String sessionId,
            List<String> images,
            List<ChatAttachmentRef> attachments,
            String requestId,
            String cursor,
            Long knowledgeBaseId) {}

    /** 新建会话响应体。 */
    record NewSessionResponse(String sessionId) {}

    /** 会话操作请求体。 */
    record SessionRequest(String groupId, String permission) {}

    /** 文件变更视图对象。 */
    record FileChangeView(
            long seq,
            long timestamp,
            String path,
            String diff,
            int added,
            int removed,
            String artifactId,
            long sizeBytes,
            String sha256) {}

    /** 启动流式对话。 */
    @PostMapping(value = "/agent/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("@ss.hasPermi('agent:chat:send')")
    public Flux<ServerSentEvent<Object>> stream(@RequestBody ChatRequest req) {
        String sessionId =
                req.sessionId() == null || req.sessionId().isBlank()
                        ? sessionService.create(currentUsername(), null, null)
                        : req.sessionId();
        DurableChatService durable = durableChatService.getIfAvailable();
        String username = currentUsername();
        String displayText =
                req.displayText() == null || req.displayText().isBlank()
                        ? req.message()
                        : req.displayText();
        List<ChatAttachmentRef> attachments =
                req.attachments() == null ? List.of() : req.attachments();
        attachmentService.materialize(
                username,
                sessionId,
                attachments.stream().map(ChatAttachmentRef::attachmentId).toList());
        if (durable != null) {
            return durable
                    .stream(
                            req.message(),
                            displayText,
                            sessionId,
                            username,
                            req.images(),
                            attachments,
                            req.knowledgeBaseId(),
                            req.requestId(),
                            req.cursor())
                    .map(
                            event ->
                                    ServerSentEvent.builder()
                                            .data(event)
                                            .event("durableEvent")
                                            .id(event.cursor())
                                            .build())
                    .onErrorResume(
                            error -> Flux.just(streamErrorEvent(error)));
        }
        return service.stream(
                        req.message(),
                        displayText,
                        sessionId,
                        username,
                        req.images(),
                        attachments,
                        req.knowledgeBaseId())
                .map(
                        event ->
                                ServerSentEvent.builder()
                                        .data(event)
                                        .event(resolveEventType(event))
                                        .build())
                .onErrorResume(error -> Flux.just(streamErrorEvent(error)));
    }

    /** 继续观察已存在的 Durable Turn；用于刷新页面或另一实例处理审批后重新接流。 */
    @GetMapping(value = "/agent/durable/follow", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @PreAuthorize("@ss.hasPermi('agent:chat:send')")
    public Flux<ServerSentEvent<Object>> followDurable(
            @RequestParam String sessionId,
            @RequestParam(defaultValue = "main") String threadId,
            @RequestParam String turnId,
            @RequestParam(required = false) String cursor) {
        DurableChatService durable = durableChatService.getIfAvailable();
        if (durable == null) {
            return Flux.error(new IllegalStateException("Durable runtime 未启用"));
        }
        return durable
                .follow(sessionId, threadId, turnId, currentUsername(), cursor)
                .map(
                        event ->
                                ServerSentEvent.builder()
                                        .data(event)
                                        .event("durableEvent")
                                        .id(event.cursor())
                                        .build())
                .onErrorResume(error -> Flux.just(streamErrorEvent(error)));
    }

    /** 创建新会话。 */
    @PostMapping("/sessions/create")
    @PreAuthorize("@ss.hasPermi('agent:chat:use')")
    public NewSessionResponse newSession(@RequestBody(required = false) SessionRequest request) {
        String permission = request == null ? null : request.permission();
        String username = currentUsername();
        String groupId = request == null ? null : request.groupId();
        String workspace = chatGroupService.resolveWorkspace(username, groupId);
        return new NewSessionResponse(sessionService.create(username, workspace, permission));
    }

    /** 删除会话。 */
    @DeleteMapping("/sessions/remove/{sessionId}")
    @PreAuthorize("@ss.hasPermi('agent:chat:remove')")
    public void deleteSession(@PathVariable String sessionId) {
        DurableChatService durable = durableChatService.getIfAvailable();
        if (durable != null) {
            durable.closeSession(currentUsername(), sessionId);
        }
        service.deleteSession(currentUsername(), sessionId);
    }

    /** 查询会话元数据。 */
    @GetMapping("/sessions/detail/{sessionId}")
    @PreAuthorize("@ss.hasPermi('agent:chat:use')")
    public SessionMeta sessionMeta(@PathVariable String sessionId) {
        return toMeta(sessionService.get(currentUsername(), sessionId), sessionId);
    }

    /** 更新会话工作区权限。 */
    @PutMapping("/sessions/permission/{sessionId}")
    @PreAuthorize("@ss.hasPermi('agent:chat:use')")
    public SessionMeta updatePermission(
            @PathVariable String sessionId, @RequestBody Map<String, String> body) {
        String permission = body.getOrDefault("permission", "BYPASS");
        sessionService.updatePermission(currentUsername(), sessionId, permission);
        return toMeta(sessionService.get(currentUsername(), sessionId), sessionId);
    }

    /** 将会话实体转换为前端视图对象。 */
    private SessionMeta toMeta(ChatSessionEntity session, String sessionId) {
        if (session == null) {
            return new SessionMeta(sessionId, null, null, null, false, null, null, null, null);
        }
        return new SessionMeta(
                session.getSessionId(),
                session.getWorkspaceDir(),
                chatGroupService.displayName(currentUsername(), session.getWorkspaceDir()),
                session.getPermission(),
                session.isPlanMode(),
                session.getGoal(),
                session.getAgentId(),
                session.getDurableThreadId(),
                session.getDurableTurnId());
    }

    /** 切换计划模式。 */
    @PutMapping("/sessions/plan-mode/{sessionId}")
    @PreAuthorize("@ss.hasPermi('agent:chat:use')")
    public SessionMeta updatePlanMode(
            @PathVariable String sessionId, @RequestBody Map<String, Object> body) {
        boolean planMode = Boolean.TRUE.equals(body.get("planMode"));
        service.setPlanMode(currentUsername(), sessionId, planMode);
        return toMeta(sessionService.get(currentUsername(), sessionId), sessionId);
    }

    /** 更新会话目标。 */
    @PutMapping("/sessions/goal/{sessionId}")
    @PreAuthorize("@ss.hasPermi('agent:chat:use')")
    public SessionMeta updateGoal(
            @PathVariable String sessionId, @RequestBody Map<String, String> body) {
        sessionService.updateGoal(currentUsername(), sessionId, body.get("goal"));
        return toMeta(sessionService.get(currentUsername(), sessionId), sessionId);
    }

    /** 为会话绑定自定义智能体。 */
    @PutMapping("/sessions/agent/{sessionId}")
    @PreAuthorize("@ss.hasPermi('agent:chat:use')")
    public SessionMeta updateAgent(
            @PathVariable String sessionId, @RequestBody Map<String, Object> body) {
        Object value = body.get("agentId");
        Long agentId =
                value == null || value.toString().isBlank() ? null : Long.valueOf(value.toString());
        sessionService.updateAgent(currentUsername(), sessionId, agentId);
        return toMeta(sessionService.get(currentUsername(), sessionId), sessionId);
    }

    /** 置顶或取消置顶会话。 */
    @PutMapping("/sessions/pin/{sessionId}")
    @PreAuthorize("@ss.hasPermi('agent:chat:pin')")
    public void updatePinned(
            @PathVariable String sessionId, @RequestBody Map<String, Object> body) {
        sessionService.updatePinned(
                currentUsername(), sessionId, Boolean.TRUE.equals(body.get("pinned")));
    }

    /** 归档或恢复会话。 */
    @PutMapping("/sessions/archive/{sessionId}")
    @PreAuthorize("@ss.hasPermi('agent:chat:archive')")
    public void updateArchived(
            @PathVariable String sessionId, @RequestBody Map<String, Object> body) {
        sessionService.updateArchived(
                currentUsername(), sessionId, Boolean.TRUE.equals(body.get("archived")));
    }

    /** 重命名会话。 */
    @PutMapping("/sessions/rename/{sessionId}")
    @PreAuthorize("@ss.hasPermi('agent:chat:rename')")
    public void renameSession(
            @PathVariable String sessionId, @RequestBody Map<String, Object> body) {
        try {
            sessionService.updateTitle(
                    currentUsername(), sessionId, String.valueOf(body.getOrDefault("title", "")));
        } catch (IllegalArgumentException error) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, error.getMessage(), error);
        }
    }

    /** 把会话移动到指定分组；group_id 为空时移回默认工作区。 */
    @PutMapping("/sessions/group/{sessionId}")
    @PreAuthorize("@ss.hasPermi('chat:group:manage')")
    public void moveSessionToGroup(
            @PathVariable String sessionId, @RequestBody Map<String, Object> body) {
        Object value = body.get("groupId");
        String groupId = value == null ? null : String.valueOf(value);
        String workspace = chatGroupService.resolveWorkspace(currentUsername(), groupId);
        sessionService.updateWorkspace(currentUsername(), sessionId, workspace);
    }

    /** 返回权限选项。 */
    @GetMapping("/permissions/list")
    @PreAuthorize("@ss.hasPermi('agent:chat:use')")
    public List<Map<String, String>> permissions() {
        return Arrays.stream(WorkspacePermission.values())
                .map(p -> Map.of("id", p.mode(), "label", p.label()))
                .toList();
    }

    /** 返回当前用户会话摘要。 */
    @GetMapping("/sessions/list")
    @PreAuthorize("@ss.hasPermi('agent:chat:use')")
    public List<SessionInfo> sessions() {
        return service.sessionSummaries(currentUsername());
    }

    /** 查询会话轨迹。 */
    @GetMapping("/trajectory/detail/{sessionId}")
    @PreAuthorize("@ss.hasPermi('agent:chat:query')")
    public List<TrajectoryRecord> trajectory(@PathVariable String sessionId) {
        return service.trajectory(currentUsername(), sessionId);
    }

    /** 查询会话文件变更。 */
    @GetMapping("/changes/list/{sessionId}")
    @PreAuthorize("@ss.hasPermi('agent:chat:query')")
    public List<FileChangeView> changes(@PathVariable String sessionId) {
        return service.changes(currentUsername(), sessionId).stream()
                .map(
                        change ->
                                new FileChangeView(
                                        change.seq(),
                                        change.timestamp(),
                                        change.path(),
                                        change.diff(),
                                        change.added(),
                                        change.removed(),
                                        change.artifactId(),
                                        change.sizeBytes(),
                                        change.sha256()))
                .toList();
    }

    /** 分叉会话轨迹。 */
    @PostMapping("/trajectory/fork/{sessionId}")
    @PreAuthorize("@ss.hasPermi('agent:chat:fork')")
    public List<TrajectoryRecord> fork(
            @PathVariable String sessionId, @RequestBody Map<String, String> body) {
        String newId = body.getOrDefault("newSessionId", sessionId + "-fork");
        return service.fork(currentUsername(), sessionId, newId);
    }

    /** 返回运行模式列表。 */
    @GetMapping("/modes/list")
    @PreAuthorize("@ss.hasPermi('agent:chat:use')")
    public List<Map<String, String>> modes() {
        return Arrays.stream(HarnessMode.values())
                .map(mode -> Map.of("id", mode.id(), "description", mode.description()))
                .toList();
    }

    /** 读取当前登录用户名。 */
    private String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }

    /** 把 AgentEvent 映射为 SSE 事件名。 */
    private static String resolveEventType(AgentEvent event) {
        if (event instanceof RequireUserConfirmEvent) return "confirmEvent";
        if (event instanceof TextBlockStartEvent) return "textBlockStartEvent";
        if (event instanceof TextBlockDeltaEvent) return "textBlockDeltaEvent";
        if (event instanceof TextBlockEndEvent) return "textBlockEndEvent";
        if (event instanceof ToolCallStartEvent) return "toolCallStartEvent";
        if (event instanceof ToolCallDeltaEvent) return "toolCallDeltaEvent";
        if (event instanceof ToolCallEndEvent) return "toolCallEndEvent";
        if (event instanceof ToolResultStartEvent) return "toolResultStartEvent";
        if (event instanceof ToolResultTextDeltaEvent) return "toolResultTextDeltaEvent";
        if (event instanceof ToolResultDataDeltaEvent) return "toolResultDataDeltaEvent";
        if (event instanceof ToolResultEndEvent) return "toolResultEndEvent";
        return "agentEvent";
    }

    /** 模型调用失败时通过已经建立的 SSE 流返回可读错误，避免升级成 Servlet 500。 */
    private static ServerSentEvent<Object> streamErrorEvent(Throwable error) {
        log.error("Agent stream failed", error);
        return ServerSentEvent.<Object>builder()
                .event("streamErrorEvent")
                .data(Map.of("message", streamErrorMessage(error)))
                .build();
    }

    /** 把模型 SDK 异常转换为面向用户的提示，不泄露请求头或密钥。 */
    private static String streamErrorMessage(Throwable error) {
        for (Throwable current = error; current != null; current = current.getCause()) {
            if (current instanceof AuthenticationException) {
                return "模型服务鉴权失败，请检查 HARNESS_MODEL_API_KEY 或模型密钥是否有效。";
            }
            if (current instanceof RateLimitException) {
                return "模型调用过于频繁，请稍后重试。";
            }
            if (current instanceof BadRequestException) {
                return "模型请求参数错误，请检查模型名称和图片格式。";
            }
            if (current instanceof org.springframework.web.server.ResponseStatusException status) {
                String reason = status.getReason();
                return reason == null || reason.isBlank() ? "请求处理失败，请稍后重试。" : reason;
            }
            if (current == current.getCause()) break;
        }
        return "模型服务调用失败，请稍后重试。";
    }
}
