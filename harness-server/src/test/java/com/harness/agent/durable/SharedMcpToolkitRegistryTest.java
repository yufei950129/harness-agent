package com.harness.agent.durable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.agentscope.core.tool.AgentTool;
import io.agentscope.core.tool.Toolkit;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import io.agentscope.harness.agent.tools.McpServerConfig;
import io.agentscope.harness.agent.tools.ToolsConfig;
import io.modelcontextprotocol.spec.McpSchema;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

class SharedMcpToolkitRegistryTest {

    @Test
    void initializesServersInParallelAndReusesConnectionsByNameVersionAndOwner() {
        CountDownLatch allInitializing = new CountDownLatch(3);
        List<FakeClient> created = new CopyOnWriteArrayList<>();
        SharedMcpToolkitRegistry.ClientFactory factory =
                (name, config) -> {
                    FakeClient client = new FakeClient(name, Duration.ofMillis(250), allInitializing, false);
                    created.add(client);
                    return client;
                };
        try (var registry = registry(factory)) {
            ToolsConfig config = servers("alpha", "beta", "gamma");

            List<AgentTool> first = registry.acquire("alice", "definition-v1", config);

            assertEquals(List.of("alpha_tool", "beta_tool", "gamma_tool"), toolNames(first));
            assertEquals(3, created.size());
            created.forEach(client -> assertEquals(1, client.initializeCalls.get()));

            List<AgentTool> second = registry.acquire("alice", "definition-v1", config);
            assertEquals(toolNames(first), toolNames(second));
            assertEquals(3, created.size());
            created.forEach(client -> assertEquals(1, client.initializeCalls.get()));

            // Durable 每轮使用新的 Toolkit；正常结束只清理该轮注册表，不能关掉共享连接。
            Toolkit turnToolkit = new Toolkit();
            second.forEach(turnToolkit::registerAgentTool);
            turnToolkit.closeMcpClients();
            assertTrue(created.stream().noneMatch(client -> client.closed.get()));

            registry.acquire("bob", "definition-v1", config);
            registry.acquire("alice", "definition-v2", config);
            assertEquals(9, created.size());
        }
    }

    @Test
    void optionalFailureDoesNotBlockOtherServersAndIsIsolatedFromTheirCalls() {
        CountDownLatch allInitializing = new CountDownLatch(3);
        List<FakeClient> created = new CopyOnWriteArrayList<>();
        SharedMcpToolkitRegistry.ClientFactory factory =
                (name, config) -> {
                    FakeClient client =
                            new FakeClient(
                                    name,
                                    Duration.ofMillis(80),
                                    allInitializing,
                                    "broken".equals(name));
                    created.add(client);
                    return client;
                };
        try (var registry = registry(factory)) {
            List<AgentTool> tools =
                    registry.acquire("alice", "v1", servers("usable-a", "broken", "usable-c"));

            assertEquals(List.of("usable-a_tool", "usable-c_tool"), toolNames(tools));
            assertEquals(3, created.size());
            assertTrue(created.stream().anyMatch(client -> client.getName().equals("broken")));

            registry.acquire("alice", "v1", servers("usable-a", "broken", "usable-c"));
            created.stream()
                    .filter(
                            client ->
                                    client.getName().equals("usable-a")
                                            || client.getName().equals("usable-c"))
                    .forEach(client -> assertEquals(1, client.initializeCalls.get()));
        }
    }

    @Test
    void changedConfigurationMissesCacheAndInvalidationRetiresAfterGrace() throws Exception {
        List<FakeClient> created = new CopyOnWriteArrayList<>();
        SharedMcpToolkitRegistry.ClientFactory factory =
                (name, config) -> {
                    FakeClient client =
                            new FakeClient(name, Duration.ZERO, new CountDownLatch(0), false);
                    created.add(client);
                    return client;
                };
        try (var registry =
                new SharedMcpToolkitRegistry(
                        Duration.ofMillis(50), Executors.newFixedThreadPool(2), factory)) {
            registry.acquire("alice", "v1", oneServer("https://mcp.example.invalid/v1"));
            registry.acquire("alice", "v1", oneServer("https://mcp.example.invalid/v2"));
            assertEquals(2, created.size());

            registry.invalidateAll("test configuration update");

            awaitUntil(() -> created.stream().allMatch(client -> client.closed.get()));
            List<AgentTool> rebuilt =
                    registry.acquire("alice", "v1", oneServer("https://mcp.example.invalid/v1"));
            assertEquals(List.of("remote_tool"), toolNames(rebuilt));
            assertEquals(3, created.size());
        }
    }

    @Test
    void rejectsAcquireAfterClose() {
        SharedMcpToolkitRegistry.ClientFactory factory =
                (name, config) ->
                        new FakeClient(name, Duration.ZERO, new CountDownLatch(0), false);
        SharedMcpToolkitRegistry registry = registry(factory);
        registry.close();

        assertThrows(
                IllegalStateException.class,
                () -> registry.acquire("alice", "v1", oneServer("https://mcp.example.invalid")));
    }

    private static SharedMcpToolkitRegistry registry(
            SharedMcpToolkitRegistry.ClientFactory factory) {
        return new SharedMcpToolkitRegistry(
                Duration.ZERO, Executors.newFixedThreadPool(6), factory);
    }

    private static ToolsConfig servers(String... names) {
        ToolsConfig tools = new ToolsConfig();
        Map<String, McpServerConfig> values = new java.util.LinkedHashMap<>();
        for (String name : names) {
            McpServerConfig config = new McpServerConfig();
            config.setTransport("http");
            config.setUrl("https://" + name + ".example.invalid/mcp");
            config.setHeaders(Map.of("Authorization", "Bearer secret-" + name));
            values.put(name, config);
        }
        tools.setMcpServers(values);
        return tools;
    }

    private static ToolsConfig oneServer(String url) {
        McpServerConfig config = new McpServerConfig();
        config.setTransport("http");
        config.setUrl(url);
        ToolsConfig tools = new ToolsConfig();
        tools.setMcpServers(Map.of("remote", config));
        return tools;
    }

    private static List<String> toolNames(List<AgentTool> tools) {
        return tools.stream().map(AgentTool::getName).toList();
    }

    private static void awaitUntil(java.util.function.BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) {
            Thread.sleep(20);
        }
        assertTrue(condition.getAsBoolean(), "condition was not satisfied before timeout");
    }

    private static final class FakeClient extends McpClientWrapper {
        private final Duration delay;
        private final CountDownLatch allInitializing;
        private final boolean fail;
        private final AtomicInteger initializeCalls = new AtomicInteger();
        private final java.util.concurrent.atomic.AtomicBoolean closed =
                new java.util.concurrent.atomic.AtomicBoolean();

        private FakeClient(
                String name, Duration delay, CountDownLatch allInitializing, boolean fail) {
            super(name);
            this.delay = delay;
            this.allInitializing = allInitializing;
            this.fail = fail;
        }

        @Override
        public Mono<Void> initialize() {
            initializeCalls.incrementAndGet();
            allInitializing.countDown();
            return Mono.fromRunnable(
                    () -> {
                        try {
                            if (!allInitializing.await(2, TimeUnit.SECONDS)) {
                                throw new IllegalStateException(
                                        "MCP initializers did not overlap for " + getName());
                            }
                            if (!delay.isZero()) {
                                Thread.sleep(delay.toMillis());
                            }
                        } catch (InterruptedException interrupted) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException(interrupted);
                        }
                    })
                    .then(Mono.defer(() -> fail ? Mono.error(new IllegalStateException("broken")) : Mono.empty()));
        }

        @Override
        public Mono<List<McpSchema.Tool>> listTools() {
            return Mono.just(
                    List.of(
                            McpSchema.Tool.builder()
                                    .name(name + "_tool")
                                    .description("test tool")
                                    .build()));
        }

        @Override
        public Mono<McpSchema.CallToolResult> callTool(
                String toolName, Map<String, Object> arguments) {
            return Mono.error(new UnsupportedOperationException());
        }

        @Override
        public Mono<McpSchema.CallToolResult> callTool(
                String toolName, Map<String, Object> arguments, Map<String, Object> meta) {
            return Mono.error(new UnsupportedOperationException());
        }

        @Override
        public void close() {
            closed.set(true);
            initialized = false;
        }
    }
}
