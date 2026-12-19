package com.harness.agent.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpServer;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class McpConnectionTesterTest {

    @Test
    void sendsConfiguredHeadersDuringStreamableHttpConnectionTest() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> tenant = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/mcp", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            tenant.set(exchange.getRequestHeaders().getFirst("X-Tenant-Id"));
            exchange.getRequestBody().readAllBytes();
            byte[] body = "{\"error\":\"unauthorized\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(401, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/mcp";
            McpConnectionTester.TestResult result = new McpConnectionTester().test(
                    Map.of(
                            "name", "company",
                            "type", "streamable_http",
                            "url", url,
                            "headers",
                                    Map.of(
                                            "Authorization", "Bearer test-token",
                                            "X-Tenant-Id", "tenant-a")));

            assertFalse(result.ok());
            assertEquals("Bearer test-token", authorization.get());
            assertEquals("tenant-a", tenant.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void rejectsInvalidHeadersBeforeOpeningAConnection() {
        McpConnectionTester.TestResult result = new McpConnectionTester().test(
                Map.of(
                        "name", "company",
                        "transport", "http",
                        "url", "http://127.0.0.1:1/mcp",
                        "headers",
                                Map.of("Authorization", "secret-value\r\nX-Injected: yes")));

        assertFalse(result.ok());
        assertTrue(result.message().contains("Authorization"));
        assertFalse(result.message().contains("secret-value"));
    }
}
