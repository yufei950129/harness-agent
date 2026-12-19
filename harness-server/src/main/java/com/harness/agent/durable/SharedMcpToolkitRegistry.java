package com.harness.agent.durable;

import com.harness.agent.mcp.McpConfigChangedEvent;
import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.mcp.McpClientBuilder;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import io.agentscope.harness.agent.tools.McpConnectionException;
import io.agentscope.harness.agent.tools.McpServerConfig;
import io.agentscope.harness.agent.tools.ToolsConfig;
import io.modelcontextprotocol.spec.McpSchema;
import jakarta.annotation.PreDestroy;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Durable 模式的共享 MCP 连接池。
 *
 * <p>Durable Runtime 每轮会创建新的 Agent，但 MCP 的初始化、认证和工具发现与对话轮次
 * 无关。本注册表按“用户 + 冻结定义版本 + MCP 配置指纹”缓存已经初始化的连接与工具，
 * 并把工具引用注册到每轮独立 Toolkit。底层 {@link Toolkit} 的构建副本不拥有源 MCP
 * 客户端，因此 Agent 正常结束不会关闭共享连接。</p>
 *
 * <p>同一缓存项内的 MCP 服务在独立线程上并行初始化。单个可选服务失败只记录该服务，
 * 不影响其他服务；工具定义按配置顺序发布，避免完成顺序改变模型看到的工具列表。</p>
 */
@Component
public class SharedMcpToolkitRegistry implements AutoCloseable {

    private static final Logger log = LoggerFactory.getLogger(SharedMcpToolkitRegistry.class);
    private static final int MAX_CACHE_ENTRIES = 128;
    private static final int MAX_INITIALIZATION_THREADS = 8;
    private static final Duration DEFAULT_RETIREMENT_GRACE = Duration.ofMinutes(30);

    private final Object cacheLock = new Object();
    private final LinkedHashMap<CacheKey, CompletableFuture<CachedToolkit>> cache =
            new LinkedHashMap<>(16, 0.75f, true);
    private final ExecutorService initializationExecutor;
    private final ScheduledExecutorService retirementExecutor;
    private final ClientFactory clientFactory;
    private final Duration retirementGrace;
    private final AtomicBoolean closed = new AtomicBoolean();

    /** Spring 使用的生产构造器。 */
    public SharedMcpToolkitRegistry() {
        this(
                DEFAULT_RETIREMENT_GRACE,
                Executors.newFixedThreadPool(
                        Math.min(
                                MAX_INITIALIZATION_THREADS,
                                Math.max(4, Runtime.getRuntime().availableProcessors() * 2)),
                        daemonThreadFactory("durable-mcp-init-")),
                SharedMcpToolkitRegistry::buildClient);
    }

    /** 测试可注入时钟宽限和伪 MCP 客户端工厂。 */
    SharedMcpToolkitRegistry(
            Duration retirementGrace,
            ExecutorService initializationExecutor,
            ClientFactory clientFactory) {
        this.retirementGrace = Objects.requireNonNull(retirementGrace);
        this.initializationExecutor = Objects.requireNonNull(initializationExecutor);
        this.clientFactory = Objects.requireNonNull(clientFactory);
        this.retirementExecutor =
                Executors.newSingleThreadScheduledExecutor(
                        daemonThreadFactory("durable-mcp-retire-"));
    }

    /**
     * 获取或创建本轮可用的 MCP 工具引用。
     *
     * @param ownerUsername 冻结定义所属用户
     * @param definitionVersion 冻结的智能体定义版本
     * @param config 定义内冻结的 MCP 配置
     * @return 可注册到本轮 Toolkit 的共享工具引用
     */
    public List<AgentTool> acquire(
            String ownerUsername, String definitionVersion, ToolsConfig config) {
        Map<String, McpServerConfig> servers = config == null ? null : config.getMcpServers();
        if (servers == null || servers.isEmpty()) {
            return List.of();
        }
        CacheKey key =
                new CacheKey(
                        Objects.requireNonNull(ownerUsername, "ownerUsername"),
                        Objects.requireNonNull(definitionVersion, "definitionVersion"),
                        fingerprint(servers));
        CompletableFuture<CachedToolkit> future;
        boolean creator = false;
        synchronized (cacheLock) {
            ensureOpen();
            future = cache.get(key);
            if (future == null) {
                future = new CompletableFuture<>();
                cache.put(key, future);
                creator = true;
            }
        }
        if (creator) {
            long startedAt = System.nanoTime();
            try {
                CachedToolkit built = initialize(servers);
                if (built.tools().isEmpty() && built.failures() > 0) {
                    // 全部服务都失败时不缓存空结果，下一次请求仍可恢复。
                    synchronized (cacheLock) {
                        cache.remove(key, future);
                    }
                }
                future.complete(built);
                evictExcess();
                log.info(
                        "Shared MCP toolkit ready: owner={}, definition={}, fingerprint={}, "
                                + "tools={}, failures={}, elapsedMs={}",
                        ownerUsername,
                        definitionVersion,
                        key.fingerprintPrefix(),
                        built.tools().size(),
                        built.failures(),
                        elapsedMillis(startedAt));
            } catch (RuntimeException | Error failure) {
                synchronized (cacheLock) {
                    cache.remove(key, future);
                }
                future.completeExceptionally(failure);
                throw failure;
            }
        }
        try {
            return future.join().tools();
        } catch (CompletionException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException("MCP toolkit initialization failed", cause);
        }
    }

    /** MCP 管理配置发生变化后丢弃旧条目；在途会话有宽限期，不会立即断线。 */
    @EventListener
    public void onMcpConfigChanged(McpConfigChangedEvent event) {
        invalidateAll("mcp configuration changed: " + event.reason());
    }

    /** 让所有缓存项失效。正在使用的旧 Agent 仍持有工具引用，宽限期后统一关闭连接。 */
    public void invalidateAll(String reason) {
        List<CompletableFuture<CachedToolkit>> removed;
        synchronized (cacheLock) {
            removed = new ArrayList<>(cache.values());
            cache.clear();
        }
        for (CompletableFuture<CachedToolkit> future : removed) {
            retire(future);
        }
        if (!removed.isEmpty()) {
            log.info(
                    "Invalidated {} shared MCP toolkit entries: {}", removed.size(), reason);
        }
    }

    private CachedToolkit initialize(Map<String, McpServerConfig> servers) {
        List<Map.Entry<String, McpServerConfig>> ordered =
                servers.entrySet().stream()
                        .sorted(Map.Entry.comparingByKey())
                        .map(entry -> Map.entry(entry.getKey(), entry.getValue()))
                        .toList();
        List<Future<InitializedClient>> futures = new ArrayList<>(ordered.size());
        for (Map.Entry<String, McpServerConfig> entry : ordered) {
            futures.add(
                    initializationExecutor.submit(
                            () -> initializeOne(entry.getKey(), entry.getValue())));
        }

        List<InitializedClient> initialized = new ArrayList<>();
        List<ServerFailure> failures = new ArrayList<>();
        for (int index = 0; index < ordered.size(); index++) {
            Map.Entry<String, McpServerConfig> entry = ordered.get(index);
            try {
                initialized.add(futures.get(index).get());
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                closeInitialized(initialized);
                futures.forEach(future -> future.cancel(true));
                throw new IllegalStateException("Interrupted while initializing MCP servers", interrupted);
            } catch (ExecutionException failure) {
                Throwable cause = failure.getCause() == null ? failure : failure.getCause();
                failures.add(new ServerFailure(entry.getKey(), cause));
                log.warn(
                        "Failed to initialize MCP server '{}' ({}): {}",
                        entry.getKey(),
                        entry.getValue().getTransport(),
                        cause.toString());
            }
        }

        ServerFailure requiredFailure =
                failures.stream()
                        .filter(failure -> isRequired(servers.get(failure.serverName())))
                        .findFirst()
                        .orElse(null);
        if (requiredFailure != null) {
            closeInitialized(initialized);
            McpConnectionException exception = new McpConnectionException(requiredFailure.serverName());
            exception.initCause(requiredFailure.cause());
            throw exception;
        }

        Toolkit toolkit = new Toolkit();
        int registrationFailures = 0;
        try {
            for (InitializedClient client : initialized) {
                McpServerConfig config = servers.get(client.serverName());
                try {
                    registerInitialized(toolkit, client, config);
                } catch (RuntimeException failure) {
                    client.wrapper().close();
                    registrationFailures++;
                    log.warn(
                            "Failed to register initialized MCP server '{}': {}",
                            client.serverName(),
                            failure.toString());
                    if (isRequired(config)) {
                        toolkit.closeMcpClients();
                        McpConnectionException exception = new McpConnectionException(client.serverName());
                        exception.initCause(failure);
                        throw exception;
                    }
                }
            }
        } catch (RuntimeException | Error failure) {
            toolkit.closeMcpClients();
            for (InitializedClient client : initialized) {
                if (client.wrapper() != null) {
                    try {
                        client.wrapper().close();
                    } catch (RuntimeException ignored) {
                        // 已注册的客户端由 toolkit.closeMcpClients 关闭，这里兜底关闭未注册项。
                    }
                }
            }
            throw failure;
        }

        List<AgentTool> tools =
                toolkit.getToolNames().stream()
                        .sorted()
                        .map(toolkit::getTool)
                        .filter(Objects::nonNull)
                        .toList();
        return new CachedToolkit(toolkit, tools, failures.size() + registrationFailures);
    }

    private InitializedClient initializeOne(String name, McpServerConfig config) {
        if (name == null || name.isBlank() || config == null) {
            throw new IllegalArgumentException("MCP server name/config must not be blank or null");
        }
        McpClientWrapper wrapper = clientFactory.create(name, config);
        if (wrapper == null) {
            throw new IllegalStateException("MCP client factory returned null for '" + name + "'");
        }
        try {
            wrapper.initialize().block();
            List<McpSchema.Tool> tools = wrapper.listTools().block();
            return new InitializedClient(
                    name, wrapper, tools == null ? List.of() : List.copyOf(tools));
        } catch (RuntimeException | Error failure) {
            try {
                wrapper.close();
            } catch (RuntimeException closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }

    private static void registerInitialized(
            Toolkit toolkit, InitializedClient initialized, McpServerConfig config) {
        List<String> selected =
                initialized.tools().stream()
                        .map(McpSchema.Tool::name)
                        .filter(tool -> isToolEnabled(tool, config))
                        .toList();
        if (selected.isEmpty()) {
            initialized.wrapper().close();
            return;
        }
        CachedMcpClientWrapper view =
                new CachedMcpClientWrapper(
                        initialized.serverName(), initialized.wrapper(), initialized.tools());
        Toolkit.ToolRegistration registration =
                toolkit.registration().mcpClient(view).enableTools(selected);
        if (config.isPrefixToolNames()) {
            registration.mcpToolNamePrefix(initialized.serverName() + "__");
        }
        if (config.getPropagateMetaDefault() != null) {
            registration.propagateMeta(config.getPropagateMetaDefault());
        }
        Map<String, Boolean> overrides = config.getPropagateMetaOverrides();
        if (overrides != null) {
            overrides.forEach(registration::propagateMeta);
        }
        registration.apply();
        log.info(
                "Registered shared MCP server '{}' (transport={}, tools={})",
                initialized.serverName(),
                config.getTransport(),
                selected.size());
    }

    private static boolean isToolEnabled(String tool, McpServerConfig config) {
        if (config.getDisableTools() != null && config.getDisableTools().contains(tool)) {
            return false;
        }
        List<String> allow = config.getEnableTools();
        return allow != null && !allow.isEmpty()
                ? allow.contains(tool)
                : config.isDefaultToolsEnabled();
    }

    private static boolean isRequired(McpServerConfig config) {
        return config != null && config.isRequired();
    }

    private static void closeInitialized(List<InitializedClient> clients) {
        for (InitializedClient client : clients) {
            try {
                client.wrapper().close();
            } catch (RuntimeException failure) {
                log.warn("Failed to close MCP client '{}'", client.serverName(), failure);
            }
        }
    }

    private void evictExcess() {
        List<CompletableFuture<CachedToolkit>> evicted = new ArrayList<>();
        synchronized (cacheLock) {
            if (cache.size() <= MAX_CACHE_ENTRIES) {
                return;
            }
            var iterator = cache.entrySet().iterator();
            while (iterator.hasNext() && cache.size() > MAX_CACHE_ENTRIES) {
                var entry = iterator.next();
                if (entry.getValue().isDone()) {
                    evicted.add(entry.getValue());
                    iterator.remove();
                }
            }
        }
        evicted.forEach(this::retire);
    }

    private void retire(CompletableFuture<CachedToolkit> future) {
        future.whenComplete(
                (entry, failure) -> {
                    if (entry == null) {
                        return;
                    }
                    long delayMillis = Math.max(0, retirementGrace.toMillis());
                    if (delayMillis == 0 || closed.get()) {
                        entry.close();
                        return;
                    }
                    retirementExecutor.schedule(entry::close, delayMillis, TimeUnit.MILLISECONDS);
                });
    }

    private void ensureOpen() {
        if (closed.get()) {
            throw new IllegalStateException("Shared MCP toolkit registry is closed");
        }
    }

    @Override
    @PreDestroy
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        List<CompletableFuture<CachedToolkit>> entries;
        synchronized (cacheLock) {
            entries = new ArrayList<>(cache.values());
            cache.clear();
        }
        for (CompletableFuture<CachedToolkit> future : entries) {
            future.whenComplete((entry, failure) -> {
                if (entry != null) {
                    entry.close();
                }
            });
        }
        retirementExecutor.shutdownNow();
        initializationExecutor.shutdownNow();
    }

    private static long elapsedMillis(long startedAt) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
    }

    private static ThreadFactory daemonThreadFactory(String prefix) {
        AtomicInteger sequence = new AtomicInteger();
        return runnable -> {
            Thread thread = new Thread(runnable, prefix + sequence.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }

    /** 把 MCP 配置规范化后做 SHA-256；密钥只参与摘要，不进入缓存键或日志。 */
    static String fingerprint(Map<String, McpServerConfig> servers) {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
        List<String> names = new ArrayList<>(servers.keySet());
        names.sort(Comparator.nullsFirst(String::compareTo));
        for (String name : names) {
            McpServerConfig config = servers.get(name);
            update(digest, name);
            if (config == null) {
                update(digest, null);
                continue;
            }
            update(digest, config.getTransport());
            update(digest, config.getCommand());
            updateAll(digest, config.getArgs());
            updateMap(digest, config.getEnv());
            update(digest, config.getUrl());
            updateMap(digest, config.getHeaders());
            updateMap(digest, config.getQueryParams());
            updateAll(digest, config.getEnableTools());
            updateAll(digest, config.getDisableTools());
            update(digest, config.getTimeout() == null ? null : config.getTimeout().toString());
            update(
                    digest,
                    config.getInitializationTimeout() == null
                            ? null
                            : config.getInitializationTimeout().toString());
            update(digest, String.valueOf(config.getPropagateMeta()));
            update(digest, String.valueOf(config.getPropagateMetaDefault()));
            updateBooleanMap(digest, config.getPropagateMetaOverrides());
            update(digest, String.valueOf(config.isPrefixToolNames()));
            update(digest, String.valueOf(config.isRequired()));
            update(digest, String.valueOf(config.isDefaultToolsEnabled()));
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static void updateAll(MessageDigest digest, List<String> values) {
        if (values == null) {
            update(digest, null);
            return;
        }
        update(digest, "list:" + values.size());
        values.forEach(value -> update(digest, value));
    }

    private static void updateMap(MessageDigest digest, Map<String, String> values) {
        if (values == null) {
            update(digest, null);
            return;
        }
        update(digest, "map:" + values.size());
        values.keySet().stream()
                .sorted(Comparator.nullsFirst(String::compareTo))
                .forEach(
                        key -> {
                            update(digest, key);
                            update(digest, values.get(key));
                        });
    }

    private static void updateBooleanMap(MessageDigest digest, Map<String, Boolean> values) {
        if (values == null) {
            update(digest, null);
            return;
        }
        update(digest, "boolmap:" + values.size());
        values.keySet().stream()
                .sorted(Comparator.nullsFirst(String::compareTo))
                .forEach(
                        key -> {
                            update(digest, key);
                            update(digest, String.valueOf(values.get(key)));
                        });
    }

    private static void update(MessageDigest digest, String value) {
        if (value == null) {
            digest.update(ByteBuffer.allocate(4).putInt(-1).array());
            return;
        }
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
        digest.update(bytes);
    }

    private static McpClientWrapper buildClient(String name, McpServerConfig config) {
        String transport = config.getTransport();
        if (transport == null || transport.isBlank()) {
            throw new IllegalArgumentException(
                    "MCP server '" + name + "' is missing required 'transport' field.");
        }
        McpClientBuilder builder = McpClientBuilder.create(name);
        switch (transport.toLowerCase(Locale.ROOT)) {
            case "stdio" -> {
                if (config.getCommand() == null || config.getCommand().isBlank()) {
                    throw new IllegalArgumentException("stdio MCP server '" + name + "' requires command");
                }
                builder.stdioTransport(
                        config.getCommand(),
                        config.getArgs() == null ? List.of() : config.getArgs(),
                        config.getEnv() == null ? Map.of() : config.getEnv());
            }
            case "sse" -> {
                requireUrl(name, config);
                builder.sseTransport(config.getUrl());
                applyHttpOptions(builder, config);
            }
            case "http", "streamable-http", "streamablehttp" -> {
                requireUrl(name, config);
                builder.streamableHttpTransport(config.getUrl());
                applyHttpOptions(builder, config);
            }
            default ->
                    throw new IllegalArgumentException(
                            "MCP server '" + name + "' has unsupported transport '" + transport + "'.");
        }
        if (config.getTimeout() != null) {
            builder.timeout(config.getTimeout());
        }
        if (config.getInitializationTimeout() != null) {
            builder.initializationTimeout(config.getInitializationTimeout());
        }
        if (config.getPropagateMeta() != null) {
            builder.propagateMeta(config.getPropagateMeta());
        }
        return builder.buildAsync().block();
    }

    private static void requireUrl(String name, McpServerConfig config) {
        if (config.getUrl() == null || config.getUrl().isBlank()) {
            throw new IllegalArgumentException(
                    config.getTransport() + " MCP server '" + name + "' requires url");
        }
    }

    private static void applyHttpOptions(McpClientBuilder builder, McpServerConfig config) {
        if (config.getHeaders() != null && !config.getHeaders().isEmpty()) {
            builder.headers(config.getHeaders());
        }
        if (config.getQueryParams() != null && !config.getQueryParams().isEmpty()) {
            builder.queryParams(config.getQueryParams());
        }
    }

    @FunctionalInterface
    interface ClientFactory {
        McpClientWrapper create(String name, McpServerConfig config);
    }

    private record CacheKey(String ownerUsername, String definitionVersion, String fingerprint) {
        String fingerprintPrefix() {
            return fingerprint.substring(0, Math.min(12, fingerprint.length()));
        }
    }

    private record InitializedClient(
            String serverName, McpClientWrapper wrapper, List<McpSchema.Tool> tools) {}

    private record ServerFailure(String serverName, Throwable cause) {}

    private record CachedToolkit(Toolkit toolkit, List<AgentTool> tools, int failures)
            implements AutoCloseable {
        @Override
        public void close() {
            toolkit.closeMcpClients();
        }
    }

    /**
     * 已初始化连接的只读视图：初始化和工具发现直接返回缓存，真实调用委托给共享客户端。
     * 该视图只由缓存项持有；Durable 每轮使用的 Toolkit 副本共享 McpTool，不拥有此视图。
     */
    private static final class CachedMcpClientWrapper extends McpClientWrapper {
        private final McpClientWrapper delegate;
        private final List<McpSchema.Tool> tools;
        private final AtomicBoolean closed = new AtomicBoolean();

        CachedMcpClientWrapper(
                String name, McpClientWrapper delegate, List<McpSchema.Tool> tools) {
            super(name, delegate.getResultCustomizers());
            this.delegate = delegate;
            this.tools = List.copyOf(tools);
            this.propagateMeta = delegate.isPropagateMeta();
            this.initialized = true;
        }

        @Override
        public Mono<Void> initialize() {
            return initialized && !closed.get()
                    ? Mono.empty()
                    : Mono.error(new IllegalStateException("MCP client '" + name + "' is closed"));
        }

        @Override
        public Mono<List<McpSchema.Tool>> listTools() {
            return initialized && !closed.get()
                    ? Mono.just(tools)
                    : Mono.error(new IllegalStateException("MCP client '" + name + "' is closed"));
        }

        @Override
        public Mono<McpSchema.CallToolResult> callTool(
                String toolName, Map<String, Object> arguments) {
            return callTool(toolName, arguments, null);
        }

        @Override
        public Mono<McpSchema.CallToolResult> callTool(
                String toolName, Map<String, Object> arguments, Map<String, Object> meta) {
            return closed.get()
                    ? Mono.error(new IllegalStateException("MCP client '" + name + "' is closed"))
                    : delegate.callTool(toolName, arguments, meta);
        }

        @Override
        public void close() {
            if (closed.compareAndSet(false, true)) {
                initialized = false;
                cachedTools.clear();
                delegate.close();
            }
        }
    }
}
