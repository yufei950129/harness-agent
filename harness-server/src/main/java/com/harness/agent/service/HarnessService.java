package com.harness.agent.service;

import com.harness.agent.entity.UserEntity;
import com.harness.agent.repository.UserRepository;
import com.harness.agent.entity.CustomAgentEntity;
import com.harness.agent.service.CustomAgentService;
import com.harness.agent.config.HarnessProperties;
import com.harness.agent.service.GlobalModelService;
import com.harness.agent.service.KnowledgeRetriever;
import com.harness.agent.spi.FileChange;
import com.harness.agent.spi.FileChangeStore;
import com.harness.agent.spi.ModelConfig;
import com.harness.agent.spi.SessionSummary;
import com.harness.agent.spi.TrajectoryRecord;
import com.harness.agent.spi.TrajectoryStore;
import com.harness.agent.spi.WorkspacePermission;
import com.harness.agent.entity.ChatSessionEntity;
import com.harness.agent.session.SessionInfo;
import com.harness.agent.service.SessionService;
import com.harness.agent.session.ChatAttachmentRef;
import com.harness.agent.service.TaskExecutionGuard;
import com.harness.agent.service.ArtifactStorageService;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.event.ModelCallEndEvent;
import io.agentscope.core.event.ModelCallStartEvent;
import io.agentscope.core.event.RequireUserConfirmEvent;
import io.agentscope.core.event.TextBlockDeltaEvent;
import io.agentscope.core.event.ThinkingBlockDeltaEvent;
import io.agentscope.core.event.ToolCallDeltaEvent;
import io.agentscope.core.event.ToolCallEndEvent;
import io.agentscope.core.event.ToolCallStartEvent;
import io.agentscope.core.event.ToolResultEndEvent;
import io.agentscope.core.event.ToolResultStartEvent;
import io.agentscope.core.event.ToolResultTextDeltaEvent;
import io.agentscope.core.message.Base64Source;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.ImageBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.UserMessage;
import io.agentscope.core.model.ChatUsage;
import io.agentscope.harness.agent.HarnessAgent;
import java.io.IOException;
import java.time.Duration;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.scheduler.Schedulers;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 会话流式服务。
 *
 * <p>使用用户配置的模型执行 Agent，并把流式事件写入轨迹日志，同时捕获执行步骤和产物文件。</p>
 */
public class HarnessService {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(HarnessService.class);
    /** 产物记录序号基数，避免和文件变更序号冲突。 */
    private static final long ARTIFACT_SEQ_BASE = 1_000_000_000L;
    /** 需要导出到前端的交付文件扩展名。 */
    private static final Set<String> ARTIFACT_EXTENSIONS =
            Set.of(
                    "pptx",
                    "ppt",
                    "docx",
                    "doc",
                    "xlsx",
                    "xls",
                    "pdf",
                    "png",
                    "jpg",
                    "jpeg",
                    "gif",
                    "svg",
                    "mp4",
                    "mp3",
                    "zip",
                    "html",
                    "csv");

    /** Agent 缓存。 */
    private final AgentCache agents;
    /** 轨迹存储。 */
    private final TrajectoryStore store;
    /** 文件变更存储。 */
    private final FileChangeStore changeStore;
    /** MinIO 产物存储。 */
    private final ArtifactStorageService artifactStorage;
    /** 用户数据仓库。 */
    private final UserRepository users;
    /** 会话服务。 */
    private final SessionService sessionService;
    /** 对话分组服务。 */
    private final ChatGroupService chatGroupService;
    /** 系统提示词服务。 */
    private final SystemPromptService promptService;
    /** 自定义智能体服务。 */
    private final CustomAgentService customAgentService;
    /** 知识库检索器。 */
    private final KnowledgeRetriever knowledgeRetriever;
    /** 多副本执行协调器。 */
    private final TaskExecutionGuard executionGuard;
    /** 分布式部署配置。 */
    private final HarnessProperties.Distributed distributed;
    /** 全局模型配置。 */
    private final GlobalModelService globalModel;
    /** Durable 模式开关。 */
    private final boolean durableEnabled;
    /** 轨迹事件序号生成器。 */
    private final AtomicLong seq = new AtomicLong(0);
    /** 产物记录序号生成器。 */
    private final AtomicLong artifactSeq = new AtomicLong(0);
    /** 计划模式数据库锁的本地兜底锁表。 */
    private final ConcurrentMap<String, Object> planLocks = new ConcurrentHashMap<>();

    /** 注入会话执行所需的全部依赖。 */
    public HarnessService(
            AgentCache agents,
            TrajectoryStore store,
            FileChangeStore changeStore,
            ArtifactStorageService artifactStorage,
            UserRepository users,
            SessionService sessionService,
            ChatGroupService chatGroupService,
            SystemPromptService promptService,
            CustomAgentService customAgentService,
            KnowledgeRetriever knowledgeRetriever,
            TaskExecutionGuard executionGuard,
            HarnessProperties.Distributed distributed,
            boolean durableEnabled,
            GlobalModelService globalModel) {
        this.agents = agents;
        this.store = store;
        this.changeStore = changeStore;
        this.artifactStorage = artifactStorage;
        this.users = users;
        this.sessionService = sessionService;
        this.chatGroupService = chatGroupService;
        this.promptService = promptService;
        this.customAgentService = customAgentService;
        this.knowledgeRetriever = knowledgeRetriever;
        this.executionGuard = executionGuard;
        this.distributed = distributed;
        this.durableEnabled = durableEnabled;
        this.globalModel = globalModel;
    }

    /** 启动一次 Agent 流式执行，并返回事件流。 */
    public Flux<AgentEvent> stream(
            String message,
            String displayText,
            String sessionId,
            String username,
            List<String> images,
            List<ChatAttachmentRef> attachments,
            Long knowledgeBaseId) {
        UserEntity user = requireUser(username);
        ChatSessionEntity session = sessionService.get(username, sessionId);
        String workspace =
                session != null && session.getWorkspaceDir() != null
                        ? session.getWorkspaceDir()
                        : user.getWorkspaceDir();
        WorkspacePermission permission =
                session != null
                        ? WorkspacePermission.fromMode(session.getPermission())
                        : WorkspacePermission.FULL;
        boolean planMode = session != null && session.isPlanMode();
        String goal = session != null ? session.getGoal() : null;
        ModelConfig model = globalModel.model();
        store.append(
                username,
                userMessageRecord(sessionId, displayText, attachments, knowledgeBaseId));
        long startedAt = System.currentTimeMillis();

        HarnessAgent agent;
        CustomAgentEntity custom = session == null ? null : customAgentService.find(session.getAgentId());
        if (custom != null) {
            agent = customAgentService.getAgent(custom);
        } else {
            agent =
                    agents.get(
                            model,
                            globalModel.compactionModel(),
                            workspace,
                            permission,
                            planMode,
                            goal,
                            promptService.current(username));
            // Repair any historical drift between the session flag and the persisted AgentState,
            // so plan mode takes effect even in sessions created before the toggle was fixed.
            repairPlanMode(agent, username, sessionId, planMode);
        }
        RuntimeContext ctx =
                RuntimeContext.builder().sessionId(sessionId).userId(username).build();
        StringBuilder assistant = new StringBuilder();
        StringBuilder thinking = new StringBuilder();
        List<Map<String, Object>> steps = new ArrayList<>();
        AtomicLong stepSeq = new AtomicLong(0);
        AtomicBoolean artifactsRecorded = new AtomicBoolean(false);
        return Flux.defer(
                        () -> {
                            String contextualMessage =
                                    withKnowledgeContext(
                                            message,
                                            knowledgeRetriever.buildContext(
                                                    username, knowledgeBaseId, message));
                            return agent.streamEvents(
                                            buildUserMessage(contextualMessage, images), ctx)
                                    .doOnNext(
                                            event -> {
                                                store.append(username, toRecord(sessionId, event));
                                                if (event instanceof TextBlockDeltaEvent delta) {
                                                    assistant.append(delta.getDelta());
                                                } else if (event
                                                        instanceof ThinkingBlockDeltaEvent delta) {
                                                    thinking.append(delta.getDelta());
                                                }
                                                captureLoopStep(steps, stepSeq, event);
                                                if (event.getType()
                                                                == io.agentscope.core.event.AgentEventType
                                                                        .AGENT_END
                                                        && artifactsRecorded.compareAndSet(
                                                                false, true)) {
                                                    recordArtifacts(
                                                            username,
                                                            sessionId,
                                                            workspace,
                                                            startedAt);
                                                }
                                            })
                                    .doOnComplete(
                                            () -> {
                                                if (assistant.length() > 0
                                                        || thinking.length() > 0
                                                        || !steps.isEmpty()) {
                                                    store.append(
                                                            username,
                                                            messageRecord(
                                                                    sessionId,
                                                                    "assistant",
                                                                    assistant.toString(),
                                                                    thinking.toString(),
                                                                    steps));
                                                }
                                                if (artifactsRecorded.compareAndSet(
                                                        false, true)) {
                                                    recordArtifacts(
                                                            username,
                                                            sessionId,
                                                            workspace,
                                                            startedAt);
                                                }
                                            });
                        })
                .subscribeOn(Schedulers.boundedElastic());
    }

    /** 知识库资料作为内部上下文注入，用户消息和界面展示保持原文。 */
    private static String withKnowledgeContext(String message, String context) {
        if (context == null || context.isBlank()) return message;
        String question = message == null ? "" : message;
        return question
                + "\n\n"
                + context
                + "\n请直接回答上方的用户问题；引用知识库内容时标注来源文件名。";
    }

    /**
     * 同步计划模式只是增强能力，不能阻断正常对话。
     *
     * <p>当前 AgentScope 的 SandboxBackedFilesystem 不支持 Journal 持久化；
     * 在其中调用计划状态 API 会抛 UnsupportedOperationException。此时直接使用
     * Builder 已配置的 planMode，继续执行聊天。</p>
     */
    private void repairPlanMode(
            HarnessAgent agent, String username, String sessionId, boolean planMode) {
        try {
            boolean planActive = agent.isPlanModeActive(username, sessionId);
            if (planMode && !planActive) {
                agent.enterPlanMode(username, sessionId);
            } else if (!planMode && planActive) {
                agent.exitPlanMode(username, sessionId);
            }
        } catch (UnsupportedOperationException unsupported) {
            log.debug(
                    "Plan state journal is unavailable for sandbox-backed session {}/{}; using configured planMode={}",
                    username,
                    sessionId,
                    planMode);
        } catch (RuntimeException error) {
            // 计划状态修复失败不应把一次正常聊天升级成 HTTP 500。
            log.warn(
                    "Unable to synchronize plan state for {}/{}; continuing with configured planMode={}",
                    username,
                    sessionId,
                    planMode,
                    error);
        }
    }

    /**
     * 记录 Agent 运行期间创建或更新的交付文件，供聊天页渲染产物卡片。
     */
    private void recordArtifacts(String username, String sessionId, String workspace, long startedAt) {
        // 文件工具和沙箱导出已经会精确登记当前会话的变更。共享工作区全量扫描会把
        // 其他会话的上传文件和产物误记到当前会话，因此仅在显式开启时才启用兜底扫描。
        if (changeStore == null || !distributed.isLocalArtifactScanEnabled()) {
            return;
        }
        try {
            Set<String> existingPaths =
                    changeStore.list(username, sessionId).stream()
                            .filter(FileChange::isStoredArtifact)
                            .map(change -> normalizePath(change.path()))
                            .collect(Collectors.toSet());
            Map<String, Path> found = new LinkedHashMap<>();
            if (workspace != null && !workspace.isBlank()) {
                Path workspacePath = Paths.get(workspace).toAbsolutePath().normalize();
                collectArtifacts(workspacePath, startedAt, found, existingPaths);
            }
            for (Map.Entry<String, Path> entry : found.entrySet()) {
                ArtifactStorageService.StoredObject stored =
                        artifactStorage.storeArtifact(
                                username, sessionId, entry.getKey(), entry.getValue(), null);
                changeStore.append(
                        username,
                        sessionId,
                        new FileChange(
                                ARTIFACT_SEQ_BASE + artifactSeq.incrementAndGet(),
                                System.currentTimeMillis(),
                                entry.getKey(),
                                "",
                                0,
                                0,
                                stored.artifactId(),
                                stored.objectKey(),
                                stored.size(),
                                stored.sha256()));
            }
        } catch (Exception e) {
            log.warn("Failed to record artifacts for {}/{}", username, sessionId, e);
        }
    }

    /** 扫描工作区中的交付文件。 */
    private void collectArtifacts(
            Path root,
            long startedAt,
            Map<String, Path> found,
            Set<String> existingPaths) {
        if (!Files.isDirectory(root)) {
            return;
        }
        try (Stream<Path> stream = Files.walk(root, 6)) {
            stream.filter(Files::isRegularFile)
                    .filter(path -> !isIgnored(root, path))
                    .filter(HarnessService::isArtifact)
                    .filter(path -> lastModified(path) >= startedAt - 3_000L)
                    .forEach(
                            path -> {
                                String relative =
                                        normalizePath(root.relativize(path).toString());
                                if (!existingPaths.contains(relative)) {
                                    found.putIfAbsent(relative, path);
                                }
                            });
        } catch (IOException e) {
            log.debug("Failed to scan artifacts under {}", root, e);
        }
    }

    /** 判断文件是否属于交付产物。 */
    private static boolean isArtifact(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.startsWith("~$")) {
            return false;
        }
        int dot = name.lastIndexOf('.');
        return dot >= 0 && ARTIFACT_EXTENSIONS.contains(name.substring(dot + 1));
    }

    /** 判断扫描时是否应忽略该路径。 */
    private static boolean isIgnored(Path root, Path file) {
        String rel = root.relativize(file).toString().replace('\\', '/');
        return rel.startsWith(".git/")
                || rel.contains("/.git/")
                || rel.startsWith("node_modules/")
                || rel.contains("/node_modules/")
                || rel.startsWith("target/")
                || rel.contains("/target/")
                || rel.startsWith("dist/")
                || rel.contains("/dist/")
                || rel.startsWith(".idea/")
                || rel.contains("/.idea/")
                || rel.startsWith(".uploads/")
                || rel.contains("/.uploads/")
                || rel.startsWith(".index/")
                || rel.contains("/.index/")
                || rel.startsWith("users/")
                || rel.contains("/users/")
                || rel.startsWith(".agentscope/sessions/")
                || rel.contains("/.agentscope/sessions/")
                || rel.startsWith(".agentscope/trajectory/")
                || rel.contains("/.agentscope/trajectory/")
                || rel.startsWith(".agentscope/changes/")
                || rel.contains("/.agentscope/changes/")
                || rel.contains(".skills-cache/");
    }

    /** 读取文件最后修改时间。 */
    private static long lastModified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException e) {
            return 0L;
        }
    }

    /** 将路径统一转换为绝对规范路径。 */
    private static String normalizePath(String path) {
        if (path == null) {
            return "";
        }
        try {
            return Paths.get(path).toAbsolutePath().normalize().toString();
        } catch (Exception e) {
            return path;
        }
    }

    /** 将 Agent 循环事件转换为过程步骤记录。 */
    private static void captureLoopStep(
            List<Map<String, Object>> steps, AtomicLong stepSeq, AgentEvent event) {
        if (event instanceof ModelCallStartEvent) {
            Map<String, Object> step = new LinkedHashMap<>();
            step.put("id", stepSeq.incrementAndGet());
            step.put("kind", "model");
            step.put("title", "模型调用");
            step.put("status", "running");
            steps.add(step);
        } else if (event instanceof ModelCallEndEvent modelEnd) {
            Map<String, Object> step = lastStepOfKind(steps, "model");
            if (step == null) {
                return;
            }
            ChatUsage usage = modelEnd.getUsage();
            int input = usage == null ? 0 : usage.getInputTokens();
            int output = usage == null ? 0 : usage.getOutputTokens();
            step.put(
                    "title",
                    input > 0 || output > 0 ? "模型调用 · " + input + " → " + output + " tokens" : "模型调用完成");
            step.put("status", "done");
        } else if (event instanceof ToolCallStartEvent toolStart) {
            Map<String, Object> step = new LinkedHashMap<>();
            step.put("id", stepSeq.incrementAndGet());
            step.put("kind", "tool");
            step.put("title", "调用工具");
            step.put("toolCallId", toolStart.getToolCallId());
            step.put("toolName", toolStart.getToolCallName());
            step.put("args", "");
            step.put("result", "");
            step.put("status", "running");
            steps.add(step);
        } else if (event instanceof ToolCallDeltaEvent toolDelta) {
            Map<String, Object> step = toolStep(steps, toolDelta.getToolCallId());
            appendStepText(step, "args", toolDelta.getDelta(), 4_000);
        } else if (event instanceof ToolCallEndEvent) {
            // Keep the step running until its result arrives.
        } else if (event instanceof ToolResultStartEvent resultStart) {
            Map<String, Object> step = toolStep(steps, resultStart.getToolCallId());
            if (step != null) {
                step.put("result", "");
            }
        } else if (event instanceof ToolResultTextDeltaEvent resultDelta) {
            Map<String, Object> step = toolStep(steps, resultDelta.getToolCallId());
            appendStepText(step, "result", resultDelta.getDelta(), 8_000);
        } else if (event instanceof ToolResultEndEvent resultEnd) {
            Map<String, Object> step = toolStep(steps, resultEnd.getToolCallId());
            if (step != null) {
                boolean success =
                        resultEnd.getState() != null
                                && "SUCCESS".equals(resultEnd.getState().name());
                step.put("status", success ? "done" : "error");
                step.put("title", success ? "工具结果" : "工具执行失败");
            }
        } else if (event instanceof RequireUserConfirmEvent) {
            Map<String, Object> step = new LinkedHashMap<>();
            step.put("id", stepSeq.incrementAndGet());
            step.put("kind", "confirm");
            step.put("title", "等待用户确认");
            step.put("status", "running");
            steps.add(step);
        }
    }

    /** 按工具调用 ID 查找最近的过程步骤。 */
    private static Map<String, Object> toolStep(
            List<Map<String, Object>> steps, String toolCallId) {
        if (toolCallId == null) {
            return null;
        }
        for (int i = steps.size() - 1; i >= 0; i -= 1) {
            Map<String, Object> step = steps.get(i);
            if ("tool".equals(step.get("kind")) && toolCallId.equals(step.get("toolCallId"))) {
                return step;
            }
        }
        return null;
    }

    /** 查找指定种类的最近过程步骤。 */
    private static Map<String, Object> lastStepOfKind(
            List<Map<String, Object>> steps, String kind) {
        for (int i = steps.size() - 1; i >= 0; i -= 1) {
            Map<String, Object> step = steps.get(i);
            if (kind.equals(step.get("kind"))) {
                return step;
            }
        }
        return null;
    }

    /** 向过程步骤追加增量文本并限制长度。 */
    private static void appendStepText(
            Map<String, Object> step, String key, String delta, int maxLength) {
        if (step == null || delta == null || delta.isEmpty()) {
            return;
        }
        String current = step.getOrDefault(key, "").toString();
        String next = current + delta;
        if (next.length() > maxLength) {
            next = next.substring(next.length() - maxLength);
        }
        step.put(key, next);
    }

    /** 构造包含文本和图片的用户消息。 */
    private UserMessage buildUserMessage(String message, List<String> images) {
        if (images == null || images.isEmpty()) {
            return new UserMessage(message);
        }
        List<ContentBlock> blocks = new ArrayList<>();
        if (message != null && !message.isBlank()) {
            blocks.add(TextBlock.builder().text(message).build());
        }
        for (String data : images) {
            if (data != null && !data.isBlank()) {
                blocks.add(
                        new ImageBlock(
                                new Base64Source(
                                        imageMediaType(data), imageBase64Data(data))));
            }
        }
        if (blocks.isEmpty()) {
            return new UserMessage(message);
        }
        return new UserMessage(blocks);
    }

    /** 从 data URL 中读取图片 MIME 类型；裸 Base64 兼容为 PNG。 */
    private static String imageMediaType(String value) {
        String data = value == null ? "" : value.strip();
        if (data.startsWith("data:")) {
            int semicolon = data.indexOf(';');
            if (semicolon > 5) return data.substring(5, semicolon);
        }
        return "image/png";
    }

    /** OpenAI 兼容接口需要裸 Base64，不能包含 data URL 前缀。 */
    private static String imageBase64Data(String value) {
        String data = value == null ? "" : value.strip();
        if (!data.startsWith("data:")) return data;
        int comma = data.indexOf(',');
        return comma >= 0 ? data.substring(comma + 1) : data;
    }

    /** 返回用户所有会话的摘要列表。 */
    public List<SessionInfo> sessionSummaries(String username) {
        return store.summaries(username).stream()
                .map(
                        summary -> {
                            ChatSessionEntity meta = sessionService.get(username, summary.sessionId());
                            String workspace = meta == null ? null : meta.getWorkspaceDir();
                            String permission = meta == null ? null : meta.getPermission();
                            return new SessionInfo(
                                    summary.sessionId(),
                                    meta != null && meta.getTitle() != null
                                            ? meta.getTitle()
                                            : summary.title(),
                                    summary.updatedAt(),
                                    summary.messageCount(),
                                    workspace,
                                    chatGroupService.displayName(username, workspace),
                                    permission,
                                    meta != null && meta.isPinned(),
                                    meta != null && meta.isArchived());
                        })
                .toList();
    }

    /** 查询指定会话轨迹。 */
    public List<TrajectoryRecord> trajectory(String username, String sessionId) {
        List<TrajectoryRecord> records = store.list(username, sessionId);
        for (TrajectoryRecord record : records) {
            Map<String, Object> data = new LinkedHashMap<>(record.getData());
            Object timeline = data.get("timeline");
            if (timeline instanceof List<?> entries) {
                data.put(
                        "timeline",
                        entries.stream()
                                .filter(Map.class::isInstance)
                                .map(Map.class::cast)
                                .filter(entry -> !"model".equals(entry.get("kind")))
                                .toList());
            }
            record.setData(data);
        }
        return records;
    }

    /** 分叉会话轨迹。 */
    public List<TrajectoryRecord> fork(String username, String sourceSessionId, String newSessionId) {
        return store.fork(username, sourceSessionId, newSessionId);
    }

    /** 查询指定会话的文件变更。 */
    public List<FileChange> changes(String username, String sessionId) {
        return changeStore.list(username, sessionId);
    }

    /** 删除会话及其轨迹和文件变更。 */
    @Transactional
    public void deleteSession(String username, String sessionId) {
        for (FileChange change : changeStore.list(username, sessionId)) {
            if (!change.isStoredArtifact()) continue;
            try {
                artifactStorage.delete(change.objectKey());
            } catch (Exception error) {
                log.warn("Failed to delete artifact object {}: {}", change.objectKey(), error.getMessage());
            }
        }
        store.delete(username, sessionId);
        changeStore.delete(username, sessionId);
        sessionService.delete(username, sessionId);
    }

    /**
     * 切换会话计划模式，并同步 Agent 持久化状态。
     */
    public void setPlanMode(String username, String sessionId, boolean planMode) {
        if (durableEnabled) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Durable 会话暂不支持在已冻结定义上切换计划模式");
        }
        UserEntity user = requireUser(username);
        if (distributed.isDatabasePlanLockEnabled()) {
            TaskExecutionGuard.Lease lease =
                    executionGuard.acquire(
                            "plan-mode:" + username + ":" + sessionId,
                            Duration.ofSeconds(Math.max(30, distributed.getSchedulerLeaseSeconds())));
            if (lease == null) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "该会话计划模式正在被其他实例修改，请稍后重试");
            }
            try {
                togglePlanMode(user, username, sessionId, planMode);
            } finally {
                executionGuard.release(lease);
            }
            return;
        }

        Object lock = planLocks.computeIfAbsent(username + ":" + sessionId, key -> new Object());
        synchronized (lock) {
            togglePlanMode(user, username, sessionId, planMode);
        }
    }

    /** 在已持有锁的前提下切换计划模式。 */
    private void togglePlanMode(
            UserEntity user, String username, String sessionId, boolean planMode) {
            ChatSessionEntity session = sessionService.get(username, sessionId);
            boolean current = session != null && session.isPlanMode();
            if (current == planMode) {
                return;
            }

            ModelConfig model = globalModel.model();
            String workspace =
                    session != null && session.getWorkspaceDir() != null
                            ? session.getWorkspaceDir()
                            : user.getWorkspaceDir();
            WorkspacePermission permission =
                    session != null
                            ? WorkspacePermission.fromMode(session.getPermission())
                            : WorkspacePermission.FULL;
            String goal = session != null ? session.getGoal() : null;

            // Use a lightweight, MCP-free agent: toggling plan mode only needs to read/write the
            // persisted AgentState, and a broken remote MCP server must not delay the toggle.
            HarnessAgent agent =
                    agents.planStateAgent(
                            model,
                            globalModel.compactionModel(),
                            workspace,
                            permission,
                            planMode,
                            goal,
                            promptService.current(username));
            boolean agentUpdated = false;
            try {
                if (planMode) {
                    agent.enterPlanMode(username, sessionId);
                } else {
                    agent.exitPlanMode(username, sessionId);
                }
                agentUpdated = true;
                sessionService.updatePlanMode(username, sessionId, planMode);
            } catch (RuntimeException e) {
                if (agentUpdated) {
                    try {
                        if (planMode) {
                            agent.exitPlanMode(username, sessionId);
                        } else {
                            agent.enterPlanMode(username, sessionId);
                        }
                    } catch (RuntimeException ignored) {
                        log.warn("Failed to roll back plan state for {}/{}", username, sessionId, ignored);
                    }
                }
                log.error("Failed to toggle plan mode for {}/{}", username, sessionId, e);
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR, "计划模式切换失败，请重试", e);
            }
    }

    /** 根据用户名加载用户，失败时抛出 401。 */
    private UserEntity requireUser(String username) {
        return users.findByUsername(username)
                .orElseThrow(
                        () -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户不存在"));
    }

    /** 将 Agent 事件转换为轨迹记录。 */
    private TrajectoryRecord toRecord(String sessionId, AgentEvent event) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("eventId", event.getId());
        data.put("createdAt", event.getCreatedAt());
        data.put("type", event.getType().name());
        return new TrajectoryRecord(
                seq.incrementAndGet(),
                System.currentTimeMillis(),
                sessionId,
                "agent",
                event.getType().name(),
                data);
    }

    /** 构造消息轨迹记录（无思考内容）。 */
    private TrajectoryRecord messageRecord(String sessionId, String role, String text) {
        return messageRecord(sessionId, role, text, null, null);
    }

    /** 构造用户消息轨迹记录，含附件与知识库选择。 */
    private TrajectoryRecord userMessageRecord(
            String sessionId,
            String text,
            List<ChatAttachmentRef> attachments,
            Long knowledgeBaseId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("text", text == null ? "" : text);
        if (attachments != null && !attachments.isEmpty()) {
            data.put("attachments", attachments);
        }
        if (knowledgeBaseId != null) {
            data.put("knowledgeBaseId", knowledgeBaseId);
        }
        return new TrajectoryRecord(
                seq.incrementAndGet(),
                System.currentTimeMillis(),
                sessionId,
                "user",
                "message",
                data);
    }

    /** 构造消息轨迹记录（含思考内容）。 */
    private TrajectoryRecord messageRecord(
            String sessionId, String role, String text, String thinking) {
        return messageRecord(sessionId, role, text, thinking, null);
    }

    /** 构造消息轨迹记录（含思考内容与过程步骤）。 */
    private TrajectoryRecord messageRecord(
            String sessionId,
            String role,
            String text,
            String thinking,
            List<Map<String, Object>> steps) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("text", text);
        if (thinking != null && !thinking.isBlank()) {
            data.put("thinking", thinking);
        }
        if (steps != null && !steps.isEmpty()) {
            data.put("steps", steps);
        }
        return new TrajectoryRecord(
                seq.incrementAndGet(),
                System.currentTimeMillis(),
                sessionId,
                role,
                "message",
                data);
    }
}
