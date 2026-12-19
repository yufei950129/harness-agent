package com.harness.agent.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.harness.agent.entity.ChatSessionEntity;
import com.harness.agent.entity.FileChangeEntity;
import com.harness.agent.entity.MyDocumentEntity;
import com.harness.agent.repository.FileChangeEntityRepository;
import com.harness.agent.repository.MyDocumentRepository;
import com.harness.agent.config.CollaboraProperties;
import io.minio.StatObjectResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class MyDocumentServiceTest {

    @Test
    void saveFromArtifactCopiesOwnedArtifactIntoIndependentOwnerDocument() {
        MyDocumentRepository documents = mock(MyDocumentRepository.class);
        FileChangeEntityRepository changes = mock(FileChangeEntityRepository.class);
        SessionService sessions = mock(SessionService.class);
        ArtifactStorageService storage = mock(ArtifactStorageService.class);
        MyDocumentService service = new MyDocumentService(documents, changes, sessions, storage);

        ChatSessionEntity session = new ChatSessionEntity();
        session.setSessionId("session-1");
        session.setUsername("alice");
        when(sessions.findOwned("alice", "session-1")).thenReturn(Optional.of(session));
        FileChangeEntity artifact = new FileChangeEntity();
        artifact.setNamespace("alice");
        artifact.setSessionId("session-1");
        artifact.setArtifactId("artifact-1");
        artifact.setPath("reports/季度报告.docx");
        artifact.setObjectKey("artifacts/alice/session-1/artifact-1/report.docx");
        when(changes.findFirstByNamespaceAndSessionIdAndArtifactIdOrderBySeqDescIdDesc(
                        "alice", "session-1", "artifact-1"))
                .thenReturn(Optional.of(artifact));
        StatObjectResponse stat = mock(StatObjectResponse.class);
        String mime =
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        when(stat.contentType()).thenReturn(mime);
        when(storage.stat(artifact.getObjectKey())).thenReturn(stat);
        when(storage.copyArtifactToMyDocument(
                        eq("alice"),
                        anyString(),
                        eq("季度报告.docx"),
                        eq(artifact.getObjectKey()),
                        eq(mime)))
                .thenAnswer(
                        invocation ->
                                new ArtifactStorageService.StoredObject(
                                        invocation.getArgument(1),
                                        "my-documents/alice/"
                                                + invocation.getArgument(1)
                                                + "/季度报告.docx",
                                        1024,
                                        "sha-copy",
                                        mime));
        when(documents.save(any(MyDocumentEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MyDocumentEntity saved =
                service.saveFromArtifact("alice", "session-1", "artifact-1");

        assertEquals("alice", saved.getOwnerUsername());
        assertEquals("季度报告.docx", saved.getName());
        assertEquals("session-1", saved.getSourceSessionId());
        assertEquals("artifact-1", saved.getSourceArtifactId());
        assertEquals(MyDocumentEntity.SOURCE_AGENT, saved.getSourceType());
        assertEquals("sha-copy", saved.getSha256());
        assertEquals(1024, saved.getSizeBytes());
        verify(storage)
                .copyArtifactToMyDocument(
                        eq("alice"),
                        eq(saved.getId()),
                        eq("季度报告.docx"),
                        eq(artifact.getObjectKey()),
                        eq(mime));
        verify(documents).save(saved);
    }

    @Test
    void uploadStoresEditableLocalDocumentWithLocalSource() {
        MyDocumentRepository documents = mock(MyDocumentRepository.class);
        ArtifactStorageService storage = mock(ArtifactStorageService.class);
        CollaboraProperties properties = new CollaboraProperties();
        MyDocumentService service =
                new MyDocumentService(
                        documents,
                        mock(FileChangeEntityRepository.class),
                        mock(SessionService.class),
                        storage,
                        properties);
        String mime =
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        byte[] content = "local-document".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file =
                new MockMultipartFile("file", "本地方案.docx", mime, content);
        when(storage.storeMyDocument(
                        eq("alice"),
                        anyString(),
                        eq("本地方案.docx"),
                        any(Path.class),
                        eq(mime)))
                .thenAnswer(
                        invocation ->
                                new ArtifactStorageService.StoredObject(
                                        invocation.getArgument(1),
                                        "my-documents/alice/"
                                                + invocation.getArgument(1)
                                                + "/local.docx",
                                        content.length,
                                        "sha-upload",
                                        mime));
        when(documents.save(any(MyDocumentEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MyDocumentEntity saved = service.upload("alice", file);

        assertEquals("alice", saved.getOwnerUsername());
        assertEquals("本地方案.docx", saved.getName());
        assertEquals(MyDocumentEntity.SOURCE_LOCAL_UPLOAD, saved.getSourceType());
        assertEquals("sha-upload", saved.getSha256());
        assertEquals(content.length, saved.getSizeBytes());
        verify(documents).save(saved);
    }

    @Test
    void uploadRejectsNonEditableFormatBeforeStorage() {
        ArtifactStorageService storage = mock(ArtifactStorageService.class);
        MyDocumentService service =
                new MyDocumentService(
                        mock(MyDocumentRepository.class),
                        mock(FileChangeEntityRepository.class),
                        mock(SessionService.class),
                        storage,
                        new CollaboraProperties());
        MockMultipartFile file =
                new MockMultipartFile(
                        "file",
                        "script.exe",
                        "application/octet-stream",
                        "not-allowed".getBytes(StandardCharsets.UTF_8));

        ResponseStatusException error =
                assertThrows(ResponseStatusException.class, () -> service.upload("alice", file));

        assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, error.getStatusCode());
        verifyNoInteractions(storage);
    }

    @Test
    void anotherUserCannotReadOrDeleteOwnedDocument() {
        MyDocumentRepository documents = mock(MyDocumentRepository.class);
        ArtifactStorageService storage = mock(ArtifactStorageService.class);
        MyDocumentService service =
                new MyDocumentService(
                        documents,
                        mock(FileChangeEntityRepository.class),
                        mock(SessionService.class),
                        storage);
        when(documents.findByIdAndOwnerUsername("doc-1", "bob"))
                .thenReturn(Optional.empty());

        ResponseStatusException error =
                assertThrows(
                        ResponseStatusException.class,
                        () -> service.openContent("bob", "doc-1"));

        assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
        verifyNoInteractions(storage);
    }

    @Test
    void listUsesOneBasedPagesAndClampsPageSize() {
        MyDocumentRepository documents = mock(MyDocumentRepository.class);
        MyDocumentService service =
                new MyDocumentService(
                        documents,
                        mock(FileChangeEntityRepository.class),
                        mock(SessionService.class),
                        mock(ArtifactStorageService.class));
        Page<MyDocumentEntity> page =
                new PageImpl<>(List.of(new MyDocumentEntity()), PageRequest.of(0, 100), 1);
        when(documents.findByOwnerUsername(eq("alice"), any(Pageable.class)))
                .thenReturn(page);

        service.list("alice", 0, 500, "  ");

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(documents).findByOwnerUsername(eq("alice"), captor.capture());
        assertEquals(0, captor.getValue().getPageNumber());
        assertEquals(100, captor.getValue().getPageSize());
        assertTrue(captor.getValue().getSort().getOrderFor("updatedAt").isDescending());
    }

    @Test
    void listCanFilterByPersistedSource() {
        MyDocumentRepository documents = mock(MyDocumentRepository.class);
        MyDocumentService service =
                new MyDocumentService(
                        documents,
                        mock(FileChangeEntityRepository.class),
                        mock(SessionService.class),
                        mock(ArtifactStorageService.class));
        Page<MyDocumentEntity> result =
                new PageImpl<>(List.of(new MyDocumentEntity()), PageRequest.of(0, 10), 1);
        when(documents.searchBySource(
                        eq("alice"), eq("报告"), eq(MyDocumentEntity.SOURCE_LOCAL_UPLOAD), any(Pageable.class)))
                .thenReturn(result);

        service.list("alice", 1, 10, "报告", "local_upload");

        verify(documents)
                .searchBySource(
                        eq("alice"),
                        eq("报告"),
                        eq(MyDocumentEntity.SOURCE_LOCAL_UPLOAD),
                        any(Pageable.class));
    }
}
