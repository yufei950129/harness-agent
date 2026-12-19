package com.harness.agent.kernel;

import com.harness.agent.spi.FileChange;
import com.harness.agent.spi.FileChangeStore;
import io.agentscope.core.agent.Agent;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.middleware.ActingInput;
import io.agentscope.core.middleware.MiddlewareBase;
import io.agentscope.core.message.ToolUseBlock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Flux;

/**
 * 工具调用流水线中间件。
 *
 * <p>在记录 acting 阶段的同时，捕获 {@code write_file}/{@code edit_file} 的文件变更并生成 diff，
 * 供前端实时展示 Codex 风格的审查面板。</p>
 */
public class ToolPipelineMiddleware implements MiddlewareBase {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(ToolPipelineMiddleware.class);
    /** write_file 工具名。 */
    private static final String WRITE_FILE = "write_file";
    /** edit_file 工具名。 */
    private static final String EDIT_FILE = "edit_file";

    /** 文件变更存储。 */
    private final FileChangeStore changeStore;
    /** diff 记录序号。 */
    private final AtomicLong changeSeq = new AtomicLong(0);
    /** 会话内文件内容缓存，用于生成相邻两次编辑的差异。 */
    private final ConcurrentMap<String, String> contentCache = new ConcurrentHashMap<>();

    /** 注入文件变更存储。 */
    public ToolPipelineMiddleware(FileChangeStore changeStore) {
        this.changeStore = changeStore;
    }

    /** 工具调用前记录日志并捕获文件变更。 */
    @Override
    public Flux<AgentEvent> onActing(
            Agent agent,
            RuntimeContext ctx,
            ActingInput input,
            Function<ActingInput, Flux<AgentEvent>> next) {
        logPhase("before", input);
        captureFileChanges(ctx, input);
        return next.apply(input).doOnComplete(() -> logPhase("after", input));
    }

    /** 从本次工具调用参数中识别并记录文件写入 / 编辑。 */
    private void captureFileChanges(RuntimeContext ctx, ActingInput input) {
        if (changeStore == null || input == null || input.toolCalls() == null || ctx == null) {
            return;
        }
        String namespace = ctx.getUserId();
        String sessionId = ctx.getSessionId();
        if (namespace == null || sessionId == null) {
            return;
        }
        for (ToolUseBlock tool : input.toolCalls()) {
            String name = tool.getName();
            Map<String, Object> args = tool.getInput();
            if (args == null || name == null) {
                continue;
            }
            Object pathValue = args.get("path");
            if (!(pathValue instanceof String path) || path.isBlank()) {
                continue;
            }
            String cacheKey = sessionId + "|" + path;
            if (WRITE_FILE.equals(name)) {
                String content = asString(args.get("content"));
                String before = contentCache.getOrDefault(cacheKey, "");
                LineDiff.Result result = LineDiff.diff(before, content);
                record(namespace, sessionId, path, result);
                contentCache.put(cacheKey, content == null ? "" : content);
            } else if (EDIT_FILE.equals(name)) {
                String oldText = asString(args.get("old_string"));
                String newText = asString(args.get("new_string"));
                LineDiff.Result result = LineDiff.diff(oldText, newText);
                record(namespace, sessionId, path, result);
                String cached = contentCache.get(cacheKey);
                if (cached != null && oldText != null) {
                    contentCache.put(cacheKey, cached.replace(oldText, newText == null ? "" : newText));
                }
            }
        }
    }

    /** 把 diff 结果写入变更存储。 */
    private void record(String namespace, String sessionId, String path, LineDiff.Result result) {
        changeStore.append(
                namespace,
                sessionId,
                new FileChange(
                        changeSeq.incrementAndGet(),
                        System.currentTimeMillis(),
                        path,
                        result.text(),
                        result.added(),
                        result.removed()));
    }

    /** 把参数值安全地转换成字符串。 */
    private String asString(Object value) {
        return value == null ? null : value.toString();
    }

    /** 输出工具调用前后的简要日志。 */
    private void logPhase(String phase, ActingInput input) {
        if (input == null || input.toolCalls() == null) {
            return;
        }
        for (ToolUseBlock tool : input.toolCalls()) {
            log.info("[tool-pipeline] {} tool={} path={}", phase, tool.getName(), pathOf(tool));
        }
    }

    /** 提取工具调用的路径参数。 */
    private String pathOf(ToolUseBlock tool) {
        Map<String, Object> args = tool.getInput();
        return args == null ? null : asString(args.get("path"));
    }
}
