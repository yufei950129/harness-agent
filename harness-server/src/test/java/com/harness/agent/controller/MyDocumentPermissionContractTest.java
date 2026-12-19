package com.harness.agent.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.harness.agent.collabora.CollaboraController;
import java.lang.reflect.Method;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

/** 防止个人文档接口退回到统一粗粒度权限。 */
class MyDocumentPermissionContractTest {

    @Test
    void myDocumentEndpointsUseGranularPermissions() throws Exception {
        assertPermission(
                MyDocumentController.class,
                "saveFromArtifact",
                "@ss.hasPermi('my:document:list') and @ss.hasPermi('chat:file:read')");
        assertPermission(
                MyDocumentController.class,
                "upload",
                "@ss.hasPermi('my:document:upload')");
        assertPermission(MyDocumentController.class, "list", "@ss.hasPermi('my:document:list')");
        assertPermission(MyDocumentController.class, "get", "@ss.hasPermi('my:document:open')");
        assertPermission(
                MyDocumentController.class, "content", "@ss.hasPermi('my:document:open')");
        assertPermission(
                MyDocumentController.class,
                "download",
                "@ss.hasPermi('my:document:download')");
        assertPermission(
                MyDocumentController.class, "delete", "@ss.hasPermi('my:document:remove')");
        assertPermission(
                CollaboraController.class,
                "openMyDocument",
                "@ss.hasPermi('my:document:open')");
    }

    private static void assertPermission(
            Class<?> controller, String methodName, String expected) {
        Method method =
                Arrays.stream(controller.getDeclaredMethods())
                        .filter(candidate -> candidate.getName().equals(methodName))
                        .findFirst()
                        .orElseThrow(() -> new AssertionError("Missing method " + methodName));
        PreAuthorize annotation = method.getAnnotation(PreAuthorize.class);
        assertNotNull(annotation, methodName);
        assertEquals(expected, annotation.value(), methodName);
    }
}
