package com.harness.agent.service;

import com.harness.agent.entity.ChatSessionEntity;
import com.harness.agent.entity.FileChangeEntity;
import com.harness.agent.entity.MyDocumentEntity;
import com.harness.agent.config.CollaboraProperties;
import com.harness.agent.repository.FileChangeEntityRepository;
import com.harness.agent.repository.MyDocumentRepository;
import io.minio.GetObjectResponse;
import io.minio.StatObjectResponse;
import java.io.IOException;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** 个人文档库：保存聊天产物副本、分页查询、读取、更新与删除。 */
@Service
public class MyDocumentService {

    private final MyDocumentRepository documents;
    private final FileChangeEntityRepository changes;
    private final SessionService sessions;
    private final ArtifactStorageService storage;
    private final CollaboraProperties properties;

    @Autowired
    public MyDocumentService(
            MyDocumentRepository documents,
            FileChangeEntityRepository changes,
            SessionService sessions,
            ArtifactStorageService storage,
            CollaboraProperties properties) {
        this.documents = documents;
        this.changes = changes;
        this.sessions = sessions;
        this.storage = storage;
        this.properties = properties;
    }

    /** 兼容已有单测与手工构造。 */
    public MyDocumentService(
            MyDocumentRepository documents,
            FileChangeEntityRepository changes,
            SessionService sessions,
            ArtifactStorageService storage) {
        this(documents, changes, sessions, storage, new CollaboraProperties());
    }

    /** 将当前用户会话中的一个产物复制为独立的个人文档。 */
    public MyDocumentEntity saveFromArtifact(
            String username, String sessionId, String artifactId) {
        requireUsername(username);
        if (sessionId == null || sessionId.isBlank() || artifactId == null || artifactId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "缺少会话或产物 ID");
        }
        ChatSessionEntity session =
                sessions.findOwned(username, sessionId)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "会话不存在"));
        FileChangeEntity artifact = requireArtifact(username, session, artifactId);
        ensureArchived(username, session, artifact, artifactId);
        StatObjectResponse stat = storage.stat(artifact.getObjectKey());
        String fileName = displayName(artifact.getPath());
        String id = UUID.randomUUID().toString();
        ArtifactStorageService.StoredObject stored =
                storage.copyArtifactToMyDocument(
                        username,
                        id,
                        fileName,
                        artifact.getObjectKey(),
                        stat.contentType());
        Instant now = Instant.now();
        MyDocumentEntity entity = new MyDocumentEntity();
        entity.setId(id);
        entity.setOwnerUsername(username);
        entity.setName(fileName);
        entity.setObjectKey(stored.objectKey());
        entity.setContentType(stored.contentType());
        entity.setSizeBytes(stored.size());
        entity.setSha256(stored.sha256());
        entity.setSourceSessionId(sessionId);
        entity.setSourceArtifactId(artifactId);
        entity.setSourceType(MyDocumentEntity.SOURCE_AGENT);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        try {
            return documents.save(entity);
        } catch (RuntimeException error) {
            // 数据库写入失败时清理刚复制的对象，避免留下无主副本。
            storage.delete(stored.objectKey());
            throw error;
        }
    }

    /** 上传本地文档；只接受 Collabora 可在线编辑的文件格式。 */
    public MyDocumentEntity upload(String username, MultipartFile file) {
        requireUsername(username);
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "上传文档不能为空");
        }
        String fileName = displayName(file.getOriginalFilename());
        String extension = extensionOf(fileName);
        Set<String> editable =
                properties.getEditableExtensions().stream()
                        .filter(value -> value != null && !value.isBlank())
                        .map(value -> value.trim().toLowerCase(Locale.ROOT))
                        .collect(Collectors.toSet());
        if (extension.isEmpty() || !editable.contains(extension)) {
            throw new ResponseStatusException(
                    HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "仅支持上传可在线编辑的 Word、Excel、PowerPoint、OpenDocument、RTF、CSV/TSV 文档");
        }
        if (file.getSize() > properties.getMaxFileBytes()) {
            long megabytes = Math.max(1, properties.getMaxFileBytes() / 1024 / 1024);
            throw new ResponseStatusException(
                    HttpStatus.PAYLOAD_TOO_LARGE, "文档大小不能超过 " + megabytes + " MB");
        }
        String id = UUID.randomUUID().toString();
        String mimeType =
                resolveMimeType(file.getContentType(), fileName);
        Path temp = null;
        try {
            temp = Files.createTempFile("harness-my-document-", ".tmp");
            file.transferTo(temp);
            ArtifactStorageService.StoredObject stored =
                    storage.storeMyDocument(username, id, fileName, temp, mimeType);
            Instant now = Instant.now();
            MyDocumentEntity entity = new MyDocumentEntity();
            entity.setId(id);
            entity.setOwnerUsername(username);
            entity.setName(fileName);
            entity.setObjectKey(stored.objectKey());
            entity.setContentType(stored.contentType());
            entity.setSizeBytes(stored.size());
            entity.setSha256(stored.sha256());
            entity.setSourceType(MyDocumentEntity.SOURCE_LOCAL_UPLOAD);
            entity.setCreatedAt(now);
            entity.setUpdatedAt(now);
            try {
                return documents.save(entity);
            } catch (RuntimeException error) {
                try {
                    storage.delete(stored.objectKey());
                } catch (RuntimeException cleanupError) {
                    // 保留原始数据库异常。
                }
                throw error;
            }
        } catch (ResponseStatusException error) {
            throw error;
        } catch (Exception error) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "文档上传失败", error);
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (Exception ignored) {
                    // 临时文件清理失败不影响上传结果。
                }
            }
        }
    }

    /** 按当前用户分页查询；page 从 1 开始。 */
    public Page<MyDocumentEntity> list(
            String username, int page, int size, String keyword) {
        return list(username, page, size, keyword, null);
    }

    /** 按当前用户分页查询，可按文档来源筛选；page 从 1 开始。 */
    public Page<MyDocumentEntity> list(
            String username, int page, int size, String keyword, String source) {
        requireUsername(username);
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(100, size));
        Pageable pageable =
                PageRequest.of(
                        safePage - 1,
                        safeSize,
                        Sort.by(
                                Sort.Order.desc("updatedAt"),
                                Sort.Order.desc("createdAt"),
                                Sort.Order.desc("id")));
        String query = keyword == null ? "" : keyword.trim();
        String normalizedSource = normalizeSource(source);
        if (normalizedSource != null) {
            return documents.searchBySource(username, query, normalizedSource, pageable);
        }
        if (query.isEmpty()) {
            return documents.findByOwnerUsername(username, pageable);
        }
        return documents.findByOwnerUsernameAndNameContainingIgnoreCase(
                username, query, pageable);
    }

    /** 查询当前用户拥有的单个文档；其他用户一律表现为不存在。 */
    public MyDocumentEntity requireOwned(String username, String documentId) {
        requireUsername(username);
        if (documentId == null || documentId.isBlank()) {
            throw notFound();
        }
        return documents
                .findByIdAndOwnerUsername(documentId, username)
                .orElseThrow(MyDocumentService::notFound);
    }

    /** 打开个人文档内容流；调用方负责关闭。 */
    public OpenedDocument openContent(String username, String documentId) {
        MyDocumentEntity entity = requireOwned(username, documentId);
        StatObjectResponse stat = storage.stat(entity.getObjectKey());
        GetObjectResponse input = storage.open(entity.getObjectKey());
        return new OpenedDocument(
                input, entity.getName(), stat.contentType(), stat.size());
    }

    /** 删除当前用户自己的文档及对象副本。 */
    @Transactional
    public void delete(String username, String documentId) {
        MyDocumentEntity entity = requireOwned(username, documentId);
        storage.delete(entity.getObjectKey());
        documents.delete(entity);
    }

    private FileChangeEntity requireArtifact(
            String username, ChatSessionEntity session, String artifactId) {
        if (artifactId.startsWith("legacy-")) {
            try {
                long id = Long.parseLong(artifactId.substring("legacy-".length()));
                return changes
                        .findByIdAndNamespaceAndSessionId(id, username, session.getSessionId())
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "产物不存在"));
            } catch (NumberFormatException error) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "产物不存在");
            }
        }
        return changes
                .findFirstByNamespaceAndSessionIdAndArtifactIdOrderBySeqDescIdDesc(
                        username, session.getSessionId(), artifactId)
                .orElseThrow(
                        () ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "产物不存在"));
    }

    /** 兼容尚未上传 MinIO 的历史产物，在保存副本前先归档原产物。 */
    private void ensureArchived(
            String username,
            ChatSessionEntity session,
            FileChangeEntity artifact,
            String requestedArtifactId) {
        if (artifact.getObjectKey() != null && !artifact.getObjectKey().isBlank()) {
            return;
        }
        Path workspace = workspace(session);
        Path local = resolveInsideWorkspace(workspace, artifact.getPath());
        String relativePath = workspace.relativize(local).toString().replace('\\', '/');
        String storedId =
                artifact.getArtifactId() == null || artifact.getArtifactId().isBlank()
                        ? requestedArtifactId
                        : artifact.getArtifactId();
        ArtifactStorageService.StoredObject stored =
                storage.storeArtifact(
                        username, session.getSessionId(), relativePath, local, storedId);
        artifact.setPath(relativePath);
        artifact.setArtifactId(stored.artifactId());
        artifact.setObjectKey(stored.objectKey());
        artifact.setSizeBytes(stored.size());
        artifact.setSha256(stored.sha256());
        changes.save(artifact);
    }

    private Path workspace(ChatSessionEntity session) {
        try {
            if (session.getWorkspaceDir() == null || session.getWorkspaceDir().isBlank()) {
                throw new IOException("empty workspace");
            }
            return Path.of(session.getWorkspaceDir()).toAbsolutePath().normalize();
        } catch (Exception error) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "历史产物文件不在当前会话工作区");
        }
    }

    private Path resolveInsideWorkspace(Path workspace, String logicalPath) {
        if (logicalPath == null || logicalPath.isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "产物路径为空");
        }
        try {
            Path candidate = Path.of(logicalPath);
            List<Path> candidates =
                    candidate.isAbsolute()
                            ? List.of(candidate.toAbsolutePath().normalize())
                            : List.of(
                                    candidate.toAbsolutePath().normalize(),
                                    workspace.resolve(candidate).toAbsolutePath().normalize());
            for (Path resolved : candidates) {
                if (resolved.startsWith(workspace) && Files.isRegularFile(resolved)) {
                    return resolved;
                }
            }
        } catch (InvalidPathException error) {
            // 统一返回不存在，避免泄露宿主机路径细节。
        }
        throw new ResponseStatusException(
                HttpStatus.NOT_FOUND, "历史产物文件不在当前会话工作区");
    }

    private static String normalizeSource(String source) {
        if (source == null || source.isBlank()) return null;
        String value = source.trim().toUpperCase(Locale.ROOT);
        if (MyDocumentEntity.SOURCE_AGENT.equals(value)
                || MyDocumentEntity.SOURCE_LOCAL_UPLOAD.equals(value)) {
            return value;
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "不支持的文档来源");
    }

    private static String resolveMimeType(String supplied, String fileName) {
        if (supplied != null
                && !supplied.isBlank()
                && !"application/octet-stream".equalsIgnoreCase(supplied)) {
            return supplied;
        }
        String guessed = URLConnection.guessContentTypeFromName(fileName);
        return guessed == null ? "application/octet-stream" : guessed;
    }

    private static String extensionOf(String fileName) {
        int dot = fileName == null ? -1 : fileName.lastIndexOf('.');
        return dot >= 0 && dot < fileName.length() - 1
                ? fileName.substring(dot + 1).toLowerCase(Locale.ROOT)
                : "";
    }

    private static String displayName(String path) {
        String normalized = path == null ? "" : path.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        String name = (slash >= 0 ? normalized.substring(slash + 1) : normalized)
                .replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]+", "_")
                .trim();
        if (name.isBlank()) name = "未命名文档";
        if (name.length() <= 255) return name;
        int dot = name.lastIndexOf('.');
        if (dot > 0 && name.length() - dot <= 24) {
            String extension = name.substring(dot);
            return name.substring(0, 255 - extension.length()) + extension;
        }
        return name.substring(0, 255);
    }

    private static void requireUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户未登录");
        }
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "文档不存在");
    }

    public record OpenedDocument(
            GetObjectResponse input, String fileName, String contentType, long size) {}

}
