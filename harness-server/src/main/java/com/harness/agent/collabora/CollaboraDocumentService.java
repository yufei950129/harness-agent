package com.harness.agent.collabora;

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
import io.minio.GetObjectResponse;
import io.minio.StatObjectResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Base64;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Collabora 文件读取、版本信息与保存回写。 */
@Service
public class CollaboraDocumentService {

    private static final Logger log = LoggerFactory.getLogger(CollaboraDocumentService.class);

    private final FileChangeEntityRepository changes;
    private final ArtifactStorageService storage;
    private final SessionService sessions;
    private final CollaboraProperties properties;
    private final MyDocumentRepository myDocuments;
    private final KnowledgeDocumentRepository knowledgeDocuments;
    private final KnowledgeBaseService knowledgeBases;

    @Autowired
    public CollaboraDocumentService(
            FileChangeEntityRepository changes,
            ArtifactStorageService storage,
            SessionService sessions,
            CollaboraProperties properties,
            MyDocumentRepository myDocuments,
            KnowledgeDocumentRepository knowledgeDocuments,
            KnowledgeBaseService knowledgeBases) {
        this.changes = changes;
        this.storage = storage;
        this.sessions = sessions;
        this.properties = properties;
        this.myDocuments = myDocuments;
        this.knowledgeDocuments = knowledgeDocuments;
        this.knowledgeBases = knowledgeBases;
    }

    /** 兼容已有个人文档单测。 */
    public CollaboraDocumentService(
            FileChangeEntityRepository changes,
            ArtifactStorageService storage,
            SessionService sessions,
            CollaboraProperties properties,
            MyDocumentRepository myDocuments) {
        this(changes, storage, sessions, properties, myDocuments, null, null);
    }

    /** 兼容已有单测与手工构造。 */
    public CollaboraDocumentService(
            FileChangeEntityRepository changes,
            ArtifactStorageService storage,
            SessionService sessions,
            CollaboraProperties properties) {
        this(changes, storage, sessions, properties, null, null, null);
    }

    /** WOPI 使用的稳定、URL-safe 文件标识。 */
    public static String fileId(String sessionId, String artifactId) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString((sessionId + ":" + artifactId).getBytes(StandardCharsets.UTF_8));
    }

    /** 个人文档使用独立的命名空间，避免与会话产物文件 ID 冲突。 */
    public static String myDocumentFileId(String documentId) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(("my-document:" + documentId).getBytes(StandardCharsets.UTF_8));
    }

    /** 知识库文档使用包含知识库与文档 ID 的独立命名空间。 */
    public static String knowledgeDocumentFileId(Long knowledgeBaseId, Long documentId) {
        return Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(
                        ("knowledge-document:" + knowledgeBaseId + ":" + documentId)
                                .getBytes(StandardCharsets.UTF_8));
    }

    /** 打开前确认归属、MinIO 对象和大小；历史数据若尚未上传则拒绝编辑。 */
    public EditableDocument requireEditable(
            String username, String sessionId, String artifactId) {
        FileChangeEntity entity = requireEntity(username, sessionId, artifactId);
        if (entity.getObjectKey() == null || entity.getObjectKey().isBlank()) {
            throw new WopiException(
                    HttpStatus.CONFLICT, "历史产物尚未归档到对象存储，请先打开预览再编辑");
        }
        StatObjectResponse stat = storage.stat(entity.getObjectKey());
        String path = entity.getPath().replace('\\', '/');
        String fileName = path.substring(path.lastIndexOf('/') + 1);
        return editable(fileName, stat);
    }

    /** 打开个人文档前校验归属、对象和大小。 */
    public EditableDocument requireMyDocumentEditable(String username, String documentId) {
        MyDocumentEntity entity = requireMyDocumentEntity(username, documentId);
        requireObject(entity);
        StatObjectResponse stat = storage.stat(entity.getObjectKey());
        return editable(entity.getName(), stat);
    }

    /** 打开知识库文档前确认知识库归属、对象和大小。 */
    public EditableDocument requireKnowledgeDocumentEditable(
            String username, Long knowledgeBaseId, Long documentId) {
        KnowledgeDocumentEntity entity =
                knowledgeBases.requireOwnedDocument(username, knowledgeBaseId, documentId);
        requireObject(entity);
        StatObjectResponse stat = storage.stat(entity.getObjectKey());
        return editable(entity.getName(), stat);
    }

    /** 返回 CheckFileInfo 所需元数据。 */
    public WopiFileInfo info(WopiTokenService.WopiClaims claims) {
        if (isMyDocument(claims)) {
            return myDocumentInfo(claims);
        }
        if (isKnowledgeDocument(claims)) {
            return knowledgeDocumentInfo(claims);
        }
        FileChangeEntity entity =
                requireEntity(claims.username(), claims.sessionId(), claims.artifactId());
        requireObject(entity);
        StatObjectResponse stat = storage.stat(entity.getObjectKey());
        String version =
                entity.getSha256() == null || entity.getSha256().isBlank()
                        ? Long.toString(stat.size()) + "-" + stat.etag()
                        : entity.getSha256();
        String fileName = baseName(entity.getPath());
        return new WopiFileInfo(
                fileName,
                stat.size(),
                version,
                stat.lastModified().toInstant().toEpochMilli(),
                stat.contentType(),
                claims.writable() && stat.size() <= properties.getMaxFileBytes());
    }

    /** 打开 MinIO 对象流；调用方负责关闭。 */
    public OpenedContent openContent(WopiTokenService.WopiClaims claims) {
        if (isMyDocument(claims)) {
            return openMyDocument(claims);
        }
        if (isKnowledgeDocument(claims)) {
            return openKnowledgeDocument(claims);
        }
        FileChangeEntity entity =
                requireEntity(claims.username(), claims.sessionId(), claims.artifactId());
        requireObject(entity);
        StatObjectResponse stat = storage.stat(entity.getObjectKey());
        GetObjectResponse input = storage.open(entity.getObjectKey());
        return new OpenedContent(
                input, baseName(entity.getPath()), stat.contentType(), stat.size());
    }

    /** 保存 Collabora PutFile 内容，同时更新 MinIO、数据库元数据与会话工作区副本。 */
    public synchronized SavedContent save(
            WopiTokenService.WopiClaims claims, byte[] content) {
        if (!claims.writable()) {
            throw new WopiException(HttpStatus.FORBIDDEN, "当前 WOPI 令牌不可写");
        }
        if (content == null || content.length == 0) {
            throw new WopiException(HttpStatus.BAD_REQUEST, "不能保存空文档");
        }
        if (content.length > properties.getMaxFileBytes()) {
            throw new WopiException(HttpStatus.PAYLOAD_TOO_LARGE, "文件超过在线编辑大小限制");
        }
        if (isMyDocument(claims)) {
            return saveMyDocument(claims, content);
        }
        if (isKnowledgeDocument(claims)) {
            return saveKnowledgeDocument(claims, content);
        }
        FileChangeEntity entity =
                requireEntity(claims.username(), claims.sessionId(), claims.artifactId());
        requireObject(entity);
        String contentType = storage.stat(entity.getObjectKey()).contentType();
        ArtifactStorageService.StoredObject replaced =
                storage.replaceArtifactObject(entity.getObjectKey(), content, contentType);
        entity.setSizeBytes(replaced.size());
        entity.setSha256(replaced.sha256());
        changes.save(entity);
        mirrorToWorkspace(claims.username(), claims.sessionId(), entity, content);
        return new SavedContent(replaced.size(), replaced.sha256());
    }

    private WopiFileInfo myDocumentInfo(WopiTokenService.WopiClaims claims) {
        MyDocumentEntity entity = requireMyDocumentEntity(claims.username(), claims.artifactId());
        requireObject(entity);
        StatObjectResponse stat = storage.stat(entity.getObjectKey());
        String version =
                entity.getSha256() == null || entity.getSha256().isBlank()
                        ? Long.toString(stat.size()) + "-" + stat.etag()
                        : entity.getSha256();
        return new WopiFileInfo(
                entity.getName(),
                stat.size(),
                version,
                stat.lastModified().toInstant().toEpochMilli(),
                stat.contentType(),
                claims.writable() && stat.size() <= properties.getMaxFileBytes());
    }

    private OpenedContent openMyDocument(WopiTokenService.WopiClaims claims) {
        MyDocumentEntity entity = requireMyDocumentEntity(claims.username(), claims.artifactId());
        requireObject(entity);
        StatObjectResponse stat = storage.stat(entity.getObjectKey());
        GetObjectResponse input = storage.open(entity.getObjectKey());
        return new OpenedContent(input, entity.getName(), stat.contentType(), stat.size());
    }

    private SavedContent saveMyDocument(
            WopiTokenService.WopiClaims claims, byte[] content) {
        MyDocumentEntity entity = requireMyDocumentEntity(claims.username(), claims.artifactId());
        requireObject(entity);
        String contentType = storage.stat(entity.getObjectKey()).contentType();
        ArtifactStorageService.StoredObject replaced =
                storage.replaceArtifactObject(entity.getObjectKey(), content, contentType);
        entity.setSizeBytes(replaced.size());
        entity.setSha256(replaced.sha256());
        entity.setContentType(replaced.contentType());
        entity.setUpdatedAt(Instant.now());
        myDocuments.save(entity);
        return new SavedContent(replaced.size(), replaced.sha256());
    }

    private WopiFileInfo knowledgeDocumentInfo(WopiTokenService.WopiClaims claims) {
        KnowledgeDocumentEntity entity = requireKnowledgeDocumentEntity(claims);
        requireObject(entity);
        StatObjectResponse stat = storage.stat(entity.getObjectKey());
        String version =
                entity.getSha256() == null || entity.getSha256().isBlank()
                        ? Long.toString(stat.size()) + "-" + stat.etag()
                        : entity.getSha256();
        return new WopiFileInfo(
                entity.getName(),
                stat.size(),
                version,
                stat.lastModified().toInstant().toEpochMilli(),
                stat.contentType(),
                claims.writable() && stat.size() <= properties.getMaxFileBytes());
    }

    private OpenedContent openKnowledgeDocument(WopiTokenService.WopiClaims claims) {
        KnowledgeDocumentEntity entity = requireKnowledgeDocumentEntity(claims);
        requireObject(entity);
        StatObjectResponse stat = storage.stat(entity.getObjectKey());
        GetObjectResponse input = storage.open(entity.getObjectKey());
        return new OpenedContent(
                input, entity.getName(), stat.contentType(), stat.size());
    }

    private SavedContent saveKnowledgeDocument(
            WopiTokenService.WopiClaims claims, byte[] content) {
        KnowledgeDocumentEntity entity = requireKnowledgeDocumentEntity(claims);
        requireObject(entity);
        String contentType = storage.stat(entity.getObjectKey()).contentType();
        ArtifactStorageService.StoredObject replaced =
                storage.replaceArtifactObject(entity.getObjectKey(), content, contentType);
        boolean contentChanged = !Objects.equals(entity.getSha256(), replaced.sha256());
        entity.setSizeBytes(replaced.size());
        entity.setSha256(replaced.sha256());
        entity.setMimeType(replaced.contentType());
        entity.setUpdatedAt(Instant.now());
        knowledgeDocuments.save(entity);
        if (contentChanged) {
            knowledgeBases.requeueAfterContentChange(entity.getId());
        }
        return new SavedContent(replaced.size(), replaced.sha256());
    }

    private static boolean isMyDocument(WopiTokenService.WopiClaims claims) {
        return claims.resourceType() == WopiTokenService.ResourceType.MY_DOCUMENT;
    }

    private static boolean isKnowledgeDocument(WopiTokenService.WopiClaims claims) {
        return claims.resourceType() == WopiTokenService.ResourceType.KNOWLEDGE_DOCUMENT;
    }

    private MyDocumentEntity requireMyDocumentEntity(String username, String documentId) {
        if (myDocuments == null) {
            throw new WopiException(HttpStatus.NOT_FOUND, "文档不存在");
        }
        return myDocuments
                .findByIdAndOwnerUsername(documentId, username)
                .orElseThrow(() -> new WopiException(HttpStatus.NOT_FOUND, "文档不存在"));
    }

    private KnowledgeDocumentEntity requireKnowledgeDocumentEntity(
            WopiTokenService.WopiClaims claims) {
        if (knowledgeDocuments == null || knowledgeBases == null) {
            throw new WopiException(HttpStatus.NOT_FOUND, "文档不存在");
        }
        try {
            Long knowledgeBaseId = Long.valueOf(claims.sessionId());
            Long documentId = Long.valueOf(claims.artifactId());
            return knowledgeBases.requireOwnedDocument(
                    claims.username(), knowledgeBaseId, documentId);
        } catch (NumberFormatException error) {
            throw new WopiException(HttpStatus.NOT_FOUND, "文档不存在");
        }
    }

    private FileChangeEntity requireEntity(
            String username, String sessionId, String artifactId) {
        Optional<FileChangeEntity> found;
        if (artifactId != null && artifactId.startsWith("legacy-")) {
            try {
                long id = Long.parseLong(artifactId.substring("legacy-".length()));
                found = changes.findByIdAndNamespaceAndSessionId(id, username, sessionId);
            } catch (NumberFormatException error) {
                found = Optional.empty();
            }
        } else {
            found =
                    changes.findFirstByNamespaceAndSessionIdAndArtifactIdOrderBySeqDescIdDesc(
                            username, sessionId, artifactId);
        }
        return found.orElseThrow(
                () -> new WopiException(HttpStatus.NOT_FOUND, "产物不存在"));
    }

    private static void requireObject(FileChangeEntity entity) {
        if (entity.getObjectKey() == null || entity.getObjectKey().isBlank()) {
            throw new WopiException(HttpStatus.CONFLICT, "产物尚未归档到对象存储");
        }
    }

    private static void requireObject(MyDocumentEntity entity) {
        if (entity.getObjectKey() == null || entity.getObjectKey().isBlank()) {
            throw new WopiException(HttpStatus.CONFLICT, "个人文档尚未保存到对象存储");
        }
    }

    private static void requireObject(KnowledgeDocumentEntity entity) {
        if (entity.getObjectKey() == null || entity.getObjectKey().isBlank()) {
            throw new WopiException(HttpStatus.CONFLICT, "知识库文档尚未保存到对象存储");
        }
    }

    private EditableDocument editable(String fileName, StatObjectResponse stat) {
        if (stat.size() > properties.getMaxFileBytes()) {
            throw new WopiException(HttpStatus.PAYLOAD_TOO_LARGE, "文件超过在线编辑大小限制");
        }
        return new EditableDocument(
                fileName, extensionOf(fileName), stat.size(), stat.contentType());
    }

    private void mirrorToWorkspace(
            String username,
            String sessionId,
            FileChangeEntity entity,
            byte[] content) {
        Optional<ChatSessionEntity> found = sessions.findOwned(username, sessionId);
        if (found.isEmpty()
                || found.get().getWorkspaceDir() == null
                || found.get().getWorkspaceDir().isBlank()) {
            return;
        }
        try {
            Path root = Path.of(found.get().getWorkspaceDir()).toAbsolutePath().normalize();
            Path relative = Path.of(entity.getPath());
            Path target =
                    (relative.isAbsolute() ? relative : root.resolve(relative))
                            .toAbsolutePath()
                            .normalize();
            if (!target.startsWith(root)) {
                log.warn("Skip WOPI workspace mirror outside session root: {}", entity.getPath());
                return;
            }
            Files.createDirectories(target.getParent());
            Path temporary =
                    Files.createTempFile(target.getParent(), ".wopi-save-", ".tmp");
            try {
                Files.write(temporary, content);
                try {
                    Files.move(
                            temporary,
                            target,
                            StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (Exception error) {
            // MinIO 和数据库已经是权威副本；工作区同步失败不能反向破坏已成功保存的文档。
            log.warn(
                    "Failed to mirror WOPI save into session workspace: session={}, path={}, error={}",
                    sessionId,
                    entity.getPath(),
                    error.getMessage());
        }
    }

    private static String baseName(String path) {
        String normalized = path.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        return slash >= 0 ? normalized.substring(slash + 1) : normalized;
    }

    private static String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot >= 0 ? fileName.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }

    public record EditableDocument(
            String fileName,
            String extension,
            long size,
            String contentType) {}

    public record WopiFileInfo(
            String fileName,
            long size,
            String version,
            long lastModifiedMillis,
            String contentType,
            boolean writable) {}

    public record OpenedContent(
            GetObjectResponse input, String fileName, String contentType, long size) {}

    public record SavedContent(long size, String sha256) {}
}
