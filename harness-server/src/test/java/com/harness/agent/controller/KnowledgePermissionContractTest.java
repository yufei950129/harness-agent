package com.harness.agent.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.harness.agent.collabora.CollaboraController;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

class KnowledgePermissionContractTest {

    @Test
    void reindexUsesDedicatedPermission() throws Exception {
        Method method =
                Arrays.stream(KnowledgeBaseController.class.getDeclaredMethods())
                        .filter(candidate -> candidate.getName().equals("reindexDocument"))
                        .findFirst()
                        .orElseThrow();
        PreAuthorize annotation = method.getAnnotation(PreAuthorize.class);
        assertNotNull(annotation);
        assertEquals("@ss.hasPermi('knowledge:reindex')", annotation.value());
    }

    @Test
    void knowledgeEditUsesDedicatedPermission() throws Exception {
        assertPermission("openKnowledgeDocument", "@ss.hasPermi('knowledge:edit')");
    }

    private static void assertPermission(String methodName, String expected) {
        Method method =
                Arrays.stream(CollaboraController.class.getDeclaredMethods())
                        .filter(candidate -> candidate.getName().equals(methodName))
                        .findFirst()
                        .orElseThrow();
        PreAuthorize annotation = method.getAnnotation(PreAuthorize.class);
        assertNotNull(annotation);
        assertEquals(expected, annotation.value());
    }
}
