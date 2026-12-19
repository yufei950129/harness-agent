package com.harness.agent.collabora;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.harness.agent.config.CollaboraProperties;
import com.harness.agent.entity.ChatSessionEntity;
import com.harness.agent.entity.FileChangeEntity;
import com.harness.agent.entity.KnowledgeDocumentEntity;
import com.harness.agent.entity.MyDocumentEntity;
import com.harness.agent.repository.FileChangeEntityRepository;
import com.harness.agent.repository.KnowledgeDocumentRepository;
import com.harness.agent.repository.MyDocumentRepository;
import com.harness.agent.service.ArtifactStorageService;
import com.harness.agent.service.KnowledgeBaseService;
import com.harness.agent.service.SessionService;
import io.minio.StatObjectResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

class CollaboraDocumentServiceTest {

    @TempDir Path workspace;

    @Test
    void saveReplacesAuthoritativeObjectUpdatesMetadataAndMirrorsWorkspace() throws Exception {
        FileChangeEntityRepository repository = mock(FileChangeEntityRepository.class);
        ArtifactStorageService storage = mock(ArtifactStorageService.class);
        SessionService sessions = mock(SessionService.class);
        CollaboraProperties properties = new CollaboraProperties();
        FileChangeEntity entity = new FileChangeEntity();
        entity.setNamespace("alice");
        entity.setSessionId("session-1");
        entity.setArtifactId("artifact-1");
        entity.setPath("reports/out.docx");
        entity.setObjectKey("artifacts/alice/session-1/artifact-1/out.docx");
        entity.setSizeBytes(1L);
        when(repository.findFirstByNamespaceAndSessionIdAndArtifactIdOrderBySeqDescIdDesc(
                        "alice", "session-1", "artifact-1"))
                .thenReturn(Optional.of(entity));
        StatObjectResponse stat = mock(StatObjectResponse.class);
        String contentType =
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        when(stat.contentType()).thenReturn(contentType);
        when(storage.stat(entity.getObjectKey())).thenReturn(stat);
        byte[] saved = "edited-document".getBytes(StandardCharsets.UTF_8);
        when(storage.replaceArtifactObject(eq(entity.getObjectKey()), eq(saved), any()))
                .thenReturn(
                        new ArtifactStorageService.StoredObject(
                                "artifact-1", entity.getObjectKey(), saved.length, "hash-new", contentType));
        ChatSessionEntity session = new ChatSessionEntity();
        session.setSessionId("session-1");
        session.setUsername("alice");
        session.setWorkspaceDir(workspace.toString());
        when(sessions.findOwned("alice", "session-1")).thenReturn(Optional.of(session));
        CollaboraDocumentService service =
                new CollaboraDocumentService(repository, storage, sessions, properties);
        WopiTokenService.WopiClaims claims =
                new WopiTokenService.WopiClaims(
                        "file", "session-1", "artifact-1", "alice", Long.MAX_VALUE, true);

        CollaboraDocumentService.SavedContent result = service.save(claims, saved);

        assertEquals(saved.length, result.size());
        assertEquals("hash-new", result.sha256());
        assertEquals("hash-new", entity.getSha256());
        verify(repository).save(entity);
        assertArrayEquals(saved, Files.readAllBytes(workspace.resolve("reports/out.docx")));
    }

    @Test
    void oversizedContentIsRejectedBeforeOverwritingStorage() {
        FileChangeEntityRepository repository = mock(FileChangeEntityRepository.class);
        ArtifactStorageService storage = mock(ArtifactStorageService.class);
        SessionService sessions = mock(SessionService.class);
        CollaboraProperties properties = new CollaboraProperties();
        properties.setMaxFileBytes(4);
        CollaboraDocumentService service =
                new CollaboraDocumentService(repository, storage, sessions, properties);
        WopiTokenService.WopiClaims claims =
                new WopiTokenService.WopiClaims(
                        "file", "s", "a", "alice", Long.MAX_VALUE, true);

        WopiException error =
                assertThrows(
                        WopiException.class,
                        () -> service.save(claims, "12345".getBytes(StandardCharsets.UTF_8)));

        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, error.status());
    }

    @Test
    void savesPersonalDocumentIntoItsOwnRecordAndStorageObject() {
        FileChangeEntityRepository changes = mock(FileChangeEntityRepository.class);
        ArtifactStorageService storage = mock(ArtifactStorageService.class);
        SessionService sessions = mock(SessionService.class);
        MyDocumentRepository myDocuments = mock(MyDocumentRepository.class);
        CollaboraProperties properties = new CollaboraProperties();
        MyDocumentEntity document = new MyDocumentEntity();
        document.setId("doc-1");
        document.setOwnerUsername("alice");
        document.setName("方案.docx");
        document.setObjectKey("my-documents/alice/doc-1/方案.docx");
        document.setContentType(
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        when(myDocuments.findByIdAndOwnerUsername("doc-1", "alice"))
                .thenReturn(Optional.of(document));
        StatObjectResponse stat = mock(StatObjectResponse.class);
        String contentType = document.getContentType();
        when(stat.contentType()).thenReturn(contentType);
        when(storage.stat(document.getObjectKey())).thenReturn(stat);
        byte[] saved = "personal-edited".getBytes(StandardCharsets.UTF_8);
        when(storage.replaceArtifactObject(eq(document.getObjectKey()), eq(saved), any()))
                .thenReturn(
                        new ArtifactStorageService.StoredObject(
                                "doc-1",
                                document.getObjectKey(),
                                saved.length,
                                "sha-personal-new",
                                contentType));
        CollaboraDocumentService service =
                new CollaboraDocumentService(
                        changes, storage, sessions, properties, myDocuments);
        WopiTokenService.WopiClaims claims =
                new WopiTokenService.WopiClaims(
                        CollaboraDocumentService.myDocumentFileId("doc-1"),
                        "",
                        "doc-1",
                        "alice",
                        Long.MAX_VALUE,
                        true,
                        "https://example.test",
                        WopiTokenService.ResourceType.MY_DOCUMENT);

        CollaboraDocumentService.SavedContent result = service.save(claims, saved);

        assertEquals(saved.length, result.size());
        assertEquals("sha-personal-new", result.sha256());
        assertEquals("sha-personal-new", document.getSha256());
        assertEquals(saved.length, document.getSizeBytes());
        verify(myDocuments).save(document);
    }

    @Test
    void savesKnowledgeDocumentAndRequeuesIndexWithNewVersion() {
        FileChangeEntityRepository changes = mock(FileChangeEntityRepository.class);
        ArtifactStorageService storage = mock(ArtifactStorageService.class);
        SessionService sessions = mock(SessionService.class);
        KnowledgeDocumentRepository knowledgeDocuments = mock(KnowledgeDocumentRepository.class);
        KnowledgeBaseService knowledgeBases = mock(KnowledgeBaseService.class);
        CollaboraProperties properties = new CollaboraProperties();
        KnowledgeDocumentEntity document = new KnowledgeDocumentEntity();
        document.setId(3L);
        document.setKnowledgeBaseId(6L);
        document.setOwnerName("alice");
        document.setName("知识库方案.docx");
        document.setObjectKey("knowledge-bases/alice/6/doc/plan.docx");
        document.setSha256("old-sha");
        document.setSizeBytes(10L);
        when(knowledgeBases.requireOwnedDocument("alice", 6L, 3L)).thenReturn(document);
        StatObjectResponse stat = mock(StatObjectResponse.class);
        String contentType =
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        when(stat.contentType()).thenReturn(contentType);
        when(storage.stat(document.getObjectKey())).thenReturn(stat);
        byte[] saved = "knowledge-edited".getBytes(StandardCharsets.UTF_8);
        when(storage.replaceArtifactObject(eq(document.getObjectKey()), eq(saved), any()))
                .thenReturn(
                        new ArtifactStorageService.StoredObject(
                                "doc", document.getObjectKey(), saved.length, "new-sha", contentType));
        CollaboraDocumentService service =
                new CollaboraDocumentService(
                        changes,
                        storage,
                        sessions,
                        properties,
                        null,
                        knowledgeDocuments,
                        knowledgeBases);
        WopiTokenService.WopiClaims claims =
                new WopiTokenService.WopiClaims(
                        CollaboraDocumentService.knowledgeDocumentFileId(6L, 3L),
                        "6",
                        "3",
                        "alice",
                        Long.MAX_VALUE,
                        true,
                        "https://example.test",
                        WopiTokenService.ResourceType.KNOWLEDGE_DOCUMENT);

        CollaboraDocumentService.SavedContent result = service.save(claims, saved);

        assertEquals("new-sha", result.sha256());
        assertEquals("new-sha", document.getSha256());
        assertEquals(saved.length, document.getSizeBytes());
        verify(knowledgeDocuments).save(document);
        verify(knowledgeBases).requeueAfterContentChange(3L);
    }
}
