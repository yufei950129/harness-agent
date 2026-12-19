package com.harness.agent.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.harness.agent.config.SandboxProperties;
import com.harness.agent.config.SandboxConfigService;
import com.harness.agent.session.ChatSessionEntity;
import com.harness.agent.session.SessionService;
import com.harness.agent.storage.ArtifactStorageService;
import com.harness.agent.storage.FileChangeEntityRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

class SessionFileControllerTest {

    @TempDir Path workspace;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listsOnlyOwnedSessionWorkspaceFiles() throws Exception {
        SessionService sessions = mock(SessionService.class);
        ChatSessionEntity session = new ChatSessionEntity();
        session.setWorkspaceDir(workspace.toString());
        when(sessions.findOwned("alice", "session-1")).thenReturn(Optional.of(session));
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken("alice", "", List.of()));

        Files.writeString(workspace.resolve("report.md"), "ok");
        Files.createDirectories(workspace.resolve("nested"));
        Files.writeString(workspace.resolve("nested/data.csv"), "a,b");

        SessionFileController controller =
                new SessionFileController(
                        sessions,
                        mock(FileChangeEntityRepository.class),
                        mock(ArtifactStorageService.class),
                        new SandboxProperties(),
                        mock(SandboxConfigService.class));

        List<Map<String, String>> files = controller.files("session-1", null);

        assertEquals(List.of("nested/data.csv", "report.md"), files.stream().map(f -> f.get("rel")).toList());
        assertEquals("nested/data.csv", files.get(0).get("path"));
    }

    @Test
    void rejectsUnknownOrForeignSession() {
        SessionService sessions = mock(SessionService.class);
        when(sessions.findOwned("alice", "foreign")).thenReturn(Optional.empty());
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken("alice", "", List.of()));

        SessionFileController controller =
                new SessionFileController(
                        sessions,
                        mock(FileChangeEntityRepository.class),
                        mock(ArtifactStorageService.class),
                        new SandboxProperties(),
                        mock(SandboxConfigService.class));

        assertThrows(ResponseStatusException.class, () -> controller.files("foreign", null));
    }
}
