package com.harness.agent.mcp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class McpHeadersTest {

    @Test
    void normalizesNamesAndValuesAndPreservesOrder() {
        Map<String, String> source = new LinkedHashMap<>();
        source.put(" Authorization ", " Bearer test-token ");
        source.put("X-Tenant-Id", "tenant-a");

        Map<String, String> headers = McpHeaders.normalize(source);

        assertEquals("Bearer test-token", headers.get("Authorization"));
        assertEquals("tenant-a", headers.get("X-Tenant-Id"));
        assertEquals("Authorization", headers.keySet().iterator().next());
    }

    @Test
    void rejectsHeaderInjectionAndDoesNotEchoTheValue() {
        IllegalArgumentException error =
                assertThrows(
                        IllegalArgumentException.class,
                        () ->
                                McpHeaders.normalize(
                                        Map.of("X-Api-Key", "secret-value\r\nX-Injected: yes")));

        assertFalse(error.getMessage().contains("secret-value"));
        assertTrue(error.getMessage().contains("X-Api-Key"));
    }

    @Test
    void rejectsDuplicateNamesIgnoringCase() {
        Map<String, String> source = new LinkedHashMap<>();
        source.put("Authorization", "first");
        source.put("authorization", "second");

        IllegalArgumentException error =
                assertThrows(IllegalArgumentException.class, () -> McpHeaders.normalize(source));

        assertTrue(error.getMessage().contains("不区分大小写"));
        assertFalse(error.getMessage().contains("first"));
        assertFalse(error.getMessage().contains("second"));
    }

    @Test
    void rejectsInvalidShapesAndValues() {
        assertThrows(IllegalArgumentException.class, () -> McpHeaders.normalize("Authorization: Bearer x"));
        assertThrows(IllegalArgumentException.class, () -> McpHeaders.normalize(Map.of("Bad Name", "x")));
        assertThrows(IllegalArgumentException.class, () -> McpHeaders.normalize(Map.of("X-Empty", " ")));
        assertThrows(IllegalArgumentException.class, () -> McpHeaders.normalize(Map.of("X-Number", 42)));
        assertThrows(IllegalArgumentException.class, () -> McpHeaders.normalize(Map.of("X-Unicode", "中文")));
    }
}
