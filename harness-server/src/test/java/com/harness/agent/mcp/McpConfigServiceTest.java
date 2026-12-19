package com.harness.agent.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.harness.agent.entity.McpServerEntity;
import com.harness.agent.repository.McpServerRepo;
import com.harness.agent.service.McpConfigService;
import io.agentscope.harness.agent.tools.ToolsConfig;
import io.agentscope.harness.agent.tools.McpServerConfig;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class McpConfigServiceTest {

    @Mock private McpServerRepo servers;

    @Mock private ApplicationEventPublisher events;

    private McpConfigService service;

    @BeforeEach
    void setUp() {
        service = new McpConfigService(servers, events);
    }

    @Test
    void toolsConfigOnlyRegistersEnabledServers() {
        when(servers.findAllByOrderByIdAsc())
                .thenReturn(
                        List.of(
                                server("enabled-service", true, true),
                                server("custom-only-service", true, false),
                                server("disabled-service", false, true)));

        ToolsConfig config = service.toolsConfig();

        assertNotNull(config);
        assertTrue(config.getMcpServers().containsKey("enabled-service"));
        assertFalse(config.getMcpServers().containsKey("custom-only-service"));
        assertFalse(config.getMcpServers().containsKey("disabled-service"));
    }

    @Test
    void toolsConfigForOnlyRegistersEnabledRequestedServers() {
        when(servers.findAllByOrderByIdAsc())
                .thenReturn(
                        List.of(
                                server("enabled-service", true, true),
                                server("custom-only-service", true, false),
                                server("disabled-service", false, true)));

        ToolsConfig config =
                service.toolsConfigFor(
                        List.of(
                                "enabled-service",
                                "custom-only-service",
                                "disabled-service"));

        assertNotNull(config);
        assertTrue(config.getMcpServers().containsKey("enabled-service"));
        assertTrue(config.getMcpServers().containsKey("custom-only-service"));
        assertFalse(config.getMcpServers().containsKey("disabled-service"));
    }

    @Test
    void updateChangesConnectionSettingsButKeepsReferenceNameAndEnabledState() {
        McpServerEntity entity = server("stable-name", true, true);
        when(servers.findById(42L)).thenReturn(Optional.of(entity));
        when(servers.save(any(McpServerEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        McpServerEntity updated =
                service.update(
                        42L,
                        Map.of(
                                "name", "renamed-by-api",
                                "transport", "sse",
                                "url", "https://mcp.example.test/new",
                                "enableTools", "tool-a,tool-b",
                                "defaultTool", false));

        assertEquals("stable-name", updated.getName());
        assertTrue(updated.isEnabled());
        assertEquals("sse", updated.getTransport());
        assertEquals("https://mcp.example.test/new", updated.getUrl());
        assertEquals("tool-a,tool-b", updated.getEnableTools());
        assertFalse(updated.isDefaultTool());
        verify(events).publishEvent(any(McpConfigChangedEvent.class));
    }

    @Test
    void addAcceptsStreamableHttpTypeAndCustomHeaders() {
        when(servers.save(any(McpServerEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        McpServerEntity saved =
                service.add(
                        Map.of(
                                "name", "company",
                                "type", "streamable_http",
                                "url", "https://mcp.example.test/stream",
                                "headers",
                                        Map.of(
                                                "Authorization", "Bearer test-token",
                                                "X-Tenant-Id", "tenant-a")));

        assertEquals("http", saved.getTransport());
        assertEquals("Bearer test-token", saved.getHeaders().get("Authorization"));
        assertEquals("tenant-a", saved.getHeaders().get("X-Tenant-Id"));
        verify(events).publishEvent(any(McpConfigChangedEvent.class));
    }

    @Test
    void toolsConfigPassesCustomHeadersToRuntimeClient() {
        McpServerEntity entity = server("company", true, true);
        entity.setHeaders(Map.of("Authorization", "Bearer test-token", "X-Tenant-Id", "tenant-a"));
        when(servers.findAllByOrderByIdAsc()).thenReturn(List.of(entity));

        McpServerConfig config = service.toolsConfig().getMcpServers().get("company");

        assertEquals("Bearer test-token", config.getHeaders().get("Authorization"));
        assertEquals("tenant-a", config.getHeaders().get("X-Tenant-Id"));
    }

    @Test
    void updateRejectsInvalidHeaderWithoutPersistingTheSecret() {
        McpServerEntity entity = server("company", true, true);
        when(servers.findById(42L)).thenReturn(Optional.of(entity));

        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () ->
                                service.update(
                                        42L,
                                        Map.of(
                                                "transport", "http",
                                                "url", "https://mcp.example.test/mcp",
                                                "headers",
                                                Map.of("Authorization", "secret-value\nX-Injected: yes"))));

        assertFalse(error.getMessage().contains("secret-value"));
        assertTrue(entity.getHeaders().isEmpty());
    }

    @Test
    void stdioTransportRejectsHttpHeaders() {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () ->
                                service.add(
                                        Map.of(
                                                "name", "local",
                                                "transport", "stdio",
                                                "command", "npx",
                                                "headers",
                                                Map.of("Authorization", "test-token"))));

        assertTrue(error.getMessage().contains("stdio"));
    }

    private static McpServerEntity server(
            String name, boolean enabled, boolean defaultTool) {
        McpServerEntity entity = new McpServerEntity();
        entity.setName(name);
        entity.setTransport("http");
        entity.setUrl("https://mcp.example.test/mcp");
        entity.setEnabled(enabled);
        entity.setDefaultTool(defaultTool);
        entity.setCreatedAt(Instant.now());
        return entity;
    }
}
