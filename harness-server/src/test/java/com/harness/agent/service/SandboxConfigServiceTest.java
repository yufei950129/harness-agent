package com.harness.agent.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.harness.agent.config.SandboxProperties;
import com.harness.agent.repository.ChatSessionRepository;
import com.harness.agent.spi.FileChange;
import com.harness.agent.spi.FileChangeStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

class SandboxConfigServiceTest {

    @TempDir Path workspace;

    @Test
    void refreshedArtifactOverwritesObjectAndAppendsNewTurnRecord() throws Exception {
        SandboxProperties properties = new SandboxProperties();
        FileChangeStore changes = mock(FileChangeStore.class);
        ArtifactStorageService storage = mock(ArtifactStorageService.class);
        ChatSessionRepository sessions = mock(ChatSessionRepository.class);
        Path exported = workspace.resolve("bilibili-top20.xlsx");
        byte[] refreshed = "new-xlsx-bytes".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        Files.write(exported, refreshed);
        FileChange previous =
                new FileChange(
                        999_999_999L,
                        1_000L,
                        "bilibili-top20.xlsx",
                        "",
                        0,
                        0,
                        "artifact-stable-id",
                        "artifacts/alice/session/artifact-stable-id/old.xlsx",
                        10L,
                        "old-sha");
        when(storage.storeArtifact(
                        eq("alice"),
                        eq("session"),
                        eq("bilibili-top20.xlsx"),
                        eq(exported),
                        isNull()))
                .thenReturn(
                        new ArtifactStorageService.StoredObject(
                                "new-artifact-id",
                                "artifacts/alice/session/new-artifact-id/bilibili-top20.xlsx",
                                refreshed.length,
                                "new-sha",
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
        SandboxConfigService service =
                new SandboxConfigService(properties, changes, storage, sessions);

        FileChange result =
                service.registerArtifact("alice", "session", "bilibili-top20.xlsx", exported);

        assertNotNull(result);
        assertEquals("new-artifact-id", result.artifactId());
        assertEquals("new-sha", result.sha256());
        assertEquals(refreshed.length, result.sizeBytes());
        assertTrue(result.seq() > previous.seq());
        assertTrue(result.timestamp() > previous.timestamp());
        ArgumentCaptor<FileChange> appended = ArgumentCaptor.forClass(FileChange.class);
        verify(changes).append(eq("alice"), eq("session"), appended.capture());
        assertEquals(result, appended.getValue());
    }
}
