package com.harness.agent.service;

import com.harness.agent.entity.UserEntity;
import com.harness.agent.repository.UserRepository;
import com.harness.agent.service.ArtifactStorageService;
import com.harness.agent.entity.SysDeptEntity;
import com.harness.agent.repository.SysDeptRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import com.harness.agent.entity.DocumentStatus;
import com.harness.agent.entity.KnowledgeBaseEntity;
import com.harness.agent.entity.KnowledgeDocumentEntity;
import com.harness.agent.repository.KnowledgeBaseRepository;
import com.harness.agent.repository.KnowledgeDocumentRepository;
import com.harness.agent.repository.MilvusKnowledgeStore;

/** 用户私有知识库与文档管理。 */
@Service
public class KnowledgeBaseService {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(KnowledgeBaseService.class);

    /** 知识库仓库。 */
    private final KnowledgeBaseRepository knowledgeBases;
    /** 文档仓库。 */
    private final KnowledgeDocumentRepository documents;
    /** MinIO 对象存储服务。 */
    private final ArtifactStorageService storage;
    /** Milvus 向量存储。 */
    private final MilvusKnowledgeStore vectors;
    /** 向量化服务。 */
    private final KnowledgeEmbeddingService embeddings;
    /** 用户数据仓库。 */
    private final UserRepository users;
    /** 部门数据仓库。 */
    private final SysDeptRepository depts;

    /** 注入知识库、存储与权限相关依赖。 */
    public KnowledgeBaseService(
            KnowledgeBaseRepository knowledgeBases,
            KnowledgeDocumentRepository documents,
            ArtifactStorageService storage,
            MilvusKnowledgeStore vectors,
            KnowledgeEmbeddingService embeddings,
            UserRepository users,
            SysDeptRepository depts) {
        this.knowledgeBases = knowledgeBases;
        this.documents = documents;
        this.storage = storage;
        this.vectors = vectors;
        this.embeddings = embeddings;
        this.users = users;
        this.depts = depts;
    }

    /** 知识库视图对象。 */
    public record KnowledgeBaseView(
            Long id,
            String name,
            String description,
            String ownerName,
            boolean isPrivate,
            String embeddingModel,
            int dimension,
            int documentCount,
            int chunkCount,
            Instant createdAt,
            Instant updatedAt) {}

    /** 文档视图对象。 */
    public record DocumentView(
            Long id,
            Long knowledgeBaseId,
            String knowledgeBaseName,
            String name,
            String mimeType,
            long sizeBytes,
            DocumentStatus status,
            boolean enabled,
            int chunkCount,
            String errorMessage,
            Instant createdAt,
            Instant updatedAt) {}

    /** 文档分页结果。 */
    public record DocumentPage(
            List<DocumentView> items,
            long total,
            int page,
            int size) {}

    /** 文档分块视图对象。 */
    public record DocumentChunkView(
            int chunkIndex,
            String sourceName,
            String content) {}

    /** 创建知识库请求体。 */
    public record CreateRequest(String name, String description, Boolean isPrivate) {}

    /** 返回当前用户可见的知识库列表。 */
    @Transactional(readOnly = true)
    public List<KnowledgeBaseView> list(String username) {
        return accessibleKnowledgeBases(username).stream()
                .map(KnowledgeBaseService::toView)
                .toList();
    }

    /** 创建知识库并初始化向量配置。 */
    @Transactional
    public KnowledgeBaseView create(String username, CreateRequest request) {
        String name = request == null ? "" : trim(request.name());
        if (name.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "知识库名称不能为空");
        }
        if (name.length() > 80) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "知识库名称不能超过 80 个字符");
        }
        if (knowledgeBases.existsByOwnerNameAndName(username, name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "同名知识库已存在");
        }
        UserEntity owner = requireUser(username);
        boolean isPrivate = request.isPrivate() == null || Boolean.TRUE.equals(request.isPrivate());
        if (!isPrivate && owner.getDeptId() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "当前用户未分配部门，不能创建部门共享知识库");
        }
        Instant now = Instant.now();
        KnowledgeBaseEntity entity = new KnowledgeBaseEntity();
        entity.setOwnerName(username);
        entity.setName(name);
        entity.setDescription(truncate(request.description(), 500));
        entity.setPrivateKnowledge(isPrivate);
        entity.setEmbeddingModel(embeddings.modelName());
        entity.setDimension(embeddings.dimension());
        entity.setDocumentCount(0);
        entity.setChunkCount(0);
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        return toView(knowledgeBases.save(entity));
    }

    /** 返回知识库全部文档。 */
    @Transactional(readOnly = true)
    public List<DocumentView> listDocuments(String username, Long knowledgeBaseId) {
        KnowledgeBaseEntity knowledgeBase = requireReadable(username, knowledgeBaseId);
        return documents
                .findByKnowledgeBaseIdOrderByCreatedAtDesc(knowledgeBaseId)
                .stream()
                .map(document -> toView(document, knowledgeBase.getName()))
                .toList();
    }

    /** 分页返回知识库文档。 */
    @Transactional(readOnly = true)
    public DocumentPage pageDocuments(
            String username, Long knowledgeBaseId, int page, int size) {
        KnowledgeBaseEntity knowledgeBase = requireReadable(username, knowledgeBaseId);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        Page<KnowledgeDocumentEntity> result =
                documents.findByKnowledgeBaseId(
                        knowledgeBaseId,
                        PageRequest.of(
                                safePage,
                                safeSize,
                                Sort.by(Sort.Direction.DESC, "createdAt")));
        return new DocumentPage(
                result.getContent().stream()
                        .map(document -> toView(document, knowledgeBase.getName()))
                        .toList(),
                result.getTotalElements(),
                safePage,
                safeSize);
    }

    /** 分页返回全部可见文档，支持知识库与关键字过滤。 */
    @Transactional(readOnly = true)
    public DocumentPage pageAllDocuments(
            String username,
            Long knowledgeBaseId,
            int page,
            int size,
            String query) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(100, Math.max(1, size));
        List<KnowledgeBaseEntity> accessible = accessibleKnowledgeBases(username);
        if (knowledgeBaseId != null) {
            requireReadable(username, knowledgeBaseId);
            accessible =
                    accessible.stream()
                            .filter(item -> knowledgeBaseId.equals(item.getId()))
                            .toList();
        }
        List<Long> knowledgeBaseIds = accessible.stream().map(KnowledgeBaseEntity::getId).toList();
        if (knowledgeBaseIds.isEmpty()) {
            return new DocumentPage(List.of(), 0, safePage, safeSize);
        }
        long knowledgeBaseFilter = knowledgeBaseId == null ? 0L : knowledgeBaseId;
        String normalizedQuery =
                query == null || query.isBlank() ? "" : query.trim();
        Page<KnowledgeDocumentEntity> result =
                documents.searchAccessibleDocuments(
                        knowledgeBaseIds,
                        knowledgeBaseFilter,
                        normalizedQuery,
                        PageRequest.of(
                                safePage,
                                safeSize,
                                Sort.by(Sort.Direction.DESC, "createdAt")));
        java.util.Map<Long, String> names = new java.util.HashMap<>();
        for (KnowledgeBaseEntity knowledgeBase : accessible) {
            names.put(knowledgeBase.getId(), knowledgeBase.getName());
        }
        return new DocumentPage(
                result.getContent().stream()
                        .map(
                                document ->
                                        toView(
                                                document,
                                                names.get(document.getKnowledgeBaseId())))
                        .toList(),
                result.getTotalElements(),
                safePage,
                safeSize);
    }

    /** 返回文档向量分块内容。 */
    @Transactional(readOnly = true)
    public List<DocumentChunkView> listDocumentChunks(
            String username, Long knowledgeBaseId, Long documentId) {
        KnowledgeDocumentEntity document =
                requireDocument(username, knowledgeBaseId, documentId);
        if (document.getStatus() != DocumentStatus.READY) {
            return List.of();
        }
        return vectors.listDocumentChunks(
                        knowledgeBaseId,
                        username,
                        document.getId().toString())
                .stream()
                .map(
                        chunk ->
                                new DocumentChunkView(
                                        chunk.chunkIndex(),
                                        chunk.sourceName(),
                                        chunk.content()))
                .toList();
    }

    /** 校验并返回知识库文档实体。 */
    @Transactional(readOnly = true)
    public KnowledgeDocumentEntity requireDocument(
            String username, Long knowledgeBaseId, Long documentId) {
        requireReadable(username, knowledgeBaseId);
        return documents
                .findByIdAndKnowledgeBaseId(documentId, knowledgeBaseId)
                .orElseThrow(
                        () ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "文档不存在"));
    }

    /** 启用或禁用文档检索。 */
    @Transactional
    public DocumentView setDocumentEnabled(
            String username, Long knowledgeBaseId, Long documentId, boolean enabled) {
        KnowledgeBaseEntity knowledgeBase = requireOwned(username, knowledgeBaseId);
        KnowledgeDocumentEntity document =
                requireOwnedDocument(username, knowledgeBaseId, documentId);
        document.setEnabled(enabled);
        document.setUpdatedAt(Instant.now());
        return toView(documents.save(document), knowledgeBase.getName());
    }

    /** 返回知识库中可检索的文档 ID 列表。 */
    @Transactional(readOnly = true)
    public List<String> enabledDocumentIds(String username, Long knowledgeBaseId) {
        requireReadable(username, knowledgeBaseId);
        return documents
                .findByKnowledgeBaseIdAndStatusAndEnabledTrueOrderByCreatedAtAsc(
                        knowledgeBaseId, DocumentStatus.READY)
                .stream()
                .map(document -> document.getId().toString())
                .toList();
    }

    /** 上传文档：保存对象、登记记录并进入解析队列。 */
    @Transactional
    public DocumentView upload(
            String username, Long knowledgeBaseId, MultipartFile file) {
        KnowledgeBaseEntity knowledgeBase = requireOwned(username, knowledgeBaseId);
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请选择要上传的文档");
        }
        String originalName = safeFileName(file.getOriginalFilename());
        String documentId = UUID.randomUUID().toString();
        Path temp = null;
        try {
            temp = Files.createTempFile("harness-kb-", ".upload");
            file.transferTo(temp);
            ArtifactStorageService.StoredObject stored =
                    storage.storeKnowledgeDocument(
                            username,
                            knowledgeBaseId,
                            documentId,
                            originalName,
                            temp,
                            file.getContentType());

            Instant now = Instant.now();
            KnowledgeDocumentEntity entity = new KnowledgeDocumentEntity();
            entity.setKnowledgeBaseId(knowledgeBaseId);
            entity.setOwnerName(username);
            entity.setName(originalName);
            entity.setObjectKey(stored.objectKey());
            entity.setMimeType(stored.contentType());
            entity.setSizeBytes(stored.size());
            entity.setSha256(stored.sha256());
            entity.setStatus(DocumentStatus.PENDING);
            entity.setChunkCount(0);
            entity.setEnabled(true);
            entity.setCreatedAt(now);
            entity.setUpdatedAt(now);
            documentId = String.valueOf(stored.artifactId());
            entity = documents.save(entity);
            knowledgeBases.adjustCounts(
                    knowledgeBaseId, username, 1, 0, now);
            return toView(entity, knowledgeBase.getName());
        } catch (ResponseStatusException error) {
            throw error;
        } catch (Exception error) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "文档上传失败：" + safeMessage(error),
                    error);
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (Exception ignored) {
                    // 临时文件清理失败不影响已保存的文档。
                }
            }
        }
    }

    /** 删除文档及其向量与对象。 */
    @Transactional
    public void deleteDocument(String username, Long knowledgeBaseId, Long documentId) {
        requireOwned(username, knowledgeBaseId);
        KnowledgeDocumentEntity entity =
                documents
                        .findByIdAndKnowledgeBaseIdAndOwnerName(
                                documentId, knowledgeBaseId, username)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "文档不存在"));
        deleteVectorsQuietly(
                knowledgeBaseId,
                entity.getId().toString(),
                username);
        deleteObjectQuietly(entity.getObjectKey());
        documents.delete(entity);
        knowledgeBases.adjustCounts(
                knowledgeBaseId,
                username,
                -1,
                entity.getStatus() == DocumentStatus.READY ? -entity.getChunkCount() : 0,
                Instant.now());
    }

    /** 将已有文档重新排队，用于 OCR 修复或模型升级后重建向量。 */
    @Transactional
    public DocumentView requeueDocument(String username, Long knowledgeBaseId, Long documentId) {
        KnowledgeBaseEntity knowledgeBase = requireOwned(username, knowledgeBaseId);
        KnowledgeDocumentEntity document =
                documents
                        .findByIdAndKnowledgeBaseIdAndOwnerName(
                                documentId, knowledgeBaseId, username)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "文档不存在"));
        if (document.getStatus() == DocumentStatus.PROCESSING) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "文档正在处理中，请等待本次处理完成");
        }
        if (document.getStatus() == DocumentStatus.PENDING) {
            return toView(document, knowledgeBase.getName());
        }
        Instant now = Instant.now();
        int previousChunks =
                document.getStatus() == DocumentStatus.READY ? document.getChunkCount() : 0;
        deleteVectorsQuietly(knowledgeBaseId, documentId.toString(), username);
        if (previousChunks > 0) {
            knowledgeBases.adjustCounts(
                    knowledgeBaseId, username, 0, -previousChunks, now);
        }
        document.setStatus(DocumentStatus.PENDING);
        document.setChunkCount(0);
        document.setErrorMessage(null);
        document.setStartedAt(null);
        document.setCompletedAt(null);
        document.setUpdatedAt(now);
        document = documents.save(document);
        return toView(document, knowledgeBase.getName());
    }

    /** 在线编辑保存后立即失效旧向量并将最新内容重新排队。 */
    @Transactional
    public void requeueAfterContentChange(Long documentId) {
        KnowledgeDocumentEntity document =
                documents
                        .findById(documentId)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "文档不存在"));
        if (document.getStatus() == DocumentStatus.PENDING) {
            return;
        }
        Instant now = Instant.now();
        int previousChunks =
                document.getStatus() == DocumentStatus.READY ? document.getChunkCount() : 0;
        deleteVectorsQuietly(
                document.getKnowledgeBaseId(), documentId.toString(), document.getOwnerName());
        if (previousChunks > 0) {
            knowledgeBases.adjustCounts(
                    document.getKnowledgeBaseId(),
                    document.getOwnerName(),
                    0,
                    -previousChunks,
                    now);
        }
        document.setStatus(DocumentStatus.PENDING);
        document.setChunkCount(0);
        document.setErrorMessage(null);
        document.setStartedAt(null);
        document.setCompletedAt(null);
        document.setUpdatedAt(now);
        documents.save(document);
    }

    /** 删除知识库及其全部文档、向量与对象。 */
    @Transactional
    public void delete(String username, Long knowledgeBaseId) {
        KnowledgeBaseEntity knowledgeBase = requireOwned(username, knowledgeBaseId);
        List<KnowledgeDocumentEntity> ownedDocuments =
                documents.findByKnowledgeBaseIdAndOwnerNameOrderByCreatedAtDesc(
                        knowledgeBaseId, username);
        for (KnowledgeDocumentEntity document : ownedDocuments) {
            deleteObjectQuietly(document.getObjectKey());
        }
        try {
            vectors.deleteKnowledgeBase(knowledgeBaseId, username);
        } catch (Exception error) {
            log.warn(
                    "Milvus 知识库向量清理失败，kb={} owner={}: {}",
                    knowledgeBaseId,
                    username,
                    safeMessage(error));
        }
        documents.deleteAll(ownedDocuments);
        knowledgeBases.delete(knowledgeBase);
    }

    /** 领取下一个待解析文档，供索引 worker 使用。 */
    @Transactional
    public Long claimNextPending() {
        KnowledgeDocumentEntity next =
                documents.findFirstByStatusOrderByCreatedAtAsc(DocumentStatus.PENDING)
                        .orElse(null);
        if (next == null) return null;
        int updated =
                documents.claim(
                        next.getId(),
                        DocumentStatus.PENDING,
                        DocumentStatus.PROCESSING,
                        Instant.now());
        return updated == 1 ? next.getId() : null;
    }

    /** 读取待索引文档实体。 */
    @Transactional(readOnly = true)
    public KnowledgeDocumentEntity getForIndexing(Long documentId) {
        return documents
                .findById(documentId)
                .orElseThrow(
                        () ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "待处理文档不存在"));
    }

    /** 标记文档解析完成并更新分块统计。 */
    @Transactional
    public void markReady(Long documentId, int chunkCount) {
        KnowledgeDocumentEntity document =
                documents
                        .findById(documentId)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "待处理文档不存在"));
        Instant now = Instant.now();
        document.setStatus(DocumentStatus.READY);
        document.setChunkCount(chunkCount);
        document.setErrorMessage(null);
        document.setUpdatedAt(now);
        document.setCompletedAt(now);
        documents.save(document);
        knowledgeBases.adjustCounts(
                document.getKnowledgeBaseId(),
                document.getOwnerName(),
                0,
                chunkCount,
                now);
    }

    /** 内容版本未变化时才将解析结果标记为 READY，避免覆盖并发编辑后的新版本。 */
    @Transactional
    public boolean markReadyIfContentVersion(Long documentId, String version, int chunkCount) {
        KnowledgeDocumentEntity document =
                documents
                        .findById(documentId)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "待处理文档不存在"));
        Instant now = Instant.now();
        int updated =
                documents.completeIfVersion(
                        documentId,
                        DocumentStatus.PROCESSING,
                        DocumentStatus.READY,
                        version == null ? "" : version,
                        chunkCount,
                        now);
        if (updated != 1) return false;
        knowledgeBases.adjustCounts(
                document.getKnowledgeBaseId(),
                document.getOwnerName(),
                0,
                chunkCount,
                now);
        return true;
    }

    /** 标记文档解析失败并记录错误。 */
    @Transactional
    public void markFailed(Long documentId, String error) {
        documents
                .findById(documentId)
                .ifPresent(
                        document -> {
                            document.setStatus(DocumentStatus.FAILED);
                            document.setErrorMessage(truncate(error, 1000));
                            document.setUpdatedAt(Instant.now());
                            document.setCompletedAt(Instant.now());
                            documents.save(document);
                        });
    }

    /** 处理节点宕机后，把长时间停留在 PROCESSING 的文档重新排队。 */
    @Transactional
    public int recoverStaleProcessing(java.time.Duration staleAfter) {
        Instant cutoff = Instant.now().minus(staleAfter);
        int recovered = 0;
        for (KnowledgeDocumentEntity document :
                documents.findTop20ByStatusAndStartedAtBeforeOrderByStartedAtAsc(
                        DocumentStatus.PROCESSING, cutoff)) {
            recovered +=
                    documents.requeue(
                            document.getId(),
                            DocumentStatus.PROCESSING,
                            DocumentStatus.PENDING,
                            "上次处理超时，已重新排队",
                            Instant.now());
        }
        return recovered;
    }

    /** 校验并返回当前用户拥有的知识库。 */
    @Transactional(readOnly = true)
    public KnowledgeBaseEntity requireOwned(String username, Long knowledgeBaseId) {
        if (knowledgeBaseId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "知识库 ID 不能为空");
        }
        return knowledgeBases
                .findByIdAndOwnerName(knowledgeBaseId, username)
                .orElseThrow(
                        () ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "知识库不存在"));
    }

    /** 创建人、同部门及其下级部门可以读取；私有知识库仅创建人可以读取。 */
    public KnowledgeBaseEntity requireReadable(String username, Long knowledgeBaseId) {
        if (knowledgeBaseId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "知识库 ID 不能为空");
        }
        KnowledgeBaseEntity knowledgeBase =
                knowledgeBases
                        .findById(knowledgeBaseId)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "知识库不存在"));
        UserEntity current = requireUser(username);
        if (canRead(knowledgeBase, current)) {
            return knowledgeBase;
        }
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "知识库不存在");
    }

    /** 返回当前用户可见的知识库集合，含本部门共享知识库。 */
    private List<KnowledgeBaseEntity> accessibleKnowledgeBases(String username) {
        UserEntity current = requireUser(username);
        java.util.Map<Long, KnowledgeBaseEntity> visible = new java.util.LinkedHashMap<>();
        knowledgeBases.findByOwnerNameOrderByUpdatedAtDesc(username)
                .forEach(item -> visible.put(item.getId(), item));
        knowledgeBases.findByPrivateKnowledgeFalseOrderByUpdatedAtDesc()
                .stream()
                .filter(item -> canRead(item, current))
                .forEach(item -> visible.put(item.getId(), item));
        return visible.values().stream()
                .sorted((left, right) -> right.getUpdatedAt().compareTo(left.getUpdatedAt()))
                .toList();
    }

    /** 判断用户是否可读知识库：创建人、同部门或下级部门。 */
    private boolean canRead(KnowledgeBaseEntity knowledgeBase, UserEntity current) {
        if (current.getUsername().equals(knowledgeBase.getOwnerName())) {
            return true;
        }
        if (knowledgeBase.isPrivateKnowledge() || current.getDeptId() == null) {
            return false;
        }
        UserEntity owner =
                users.findByUsername(knowledgeBase.getOwnerName()).orElse(null);
        if (owner == null || owner.getDeptId() == null) {
            return false;
        }
        if (owner.getDeptId().equals(current.getDeptId())) {
            return true;
        }
        SysDeptEntity currentDept = depts.findById(current.getDeptId()).orElse(null);
        return currentDept != null
                && ("," + currentDept.getAncestors() + ",")
                        .contains("," + owner.getDeptId() + ",");
    }

    /** 校验并返回当前用户拥有的文档。 */
    public KnowledgeDocumentEntity requireOwnedDocument(
            String username, Long knowledgeBaseId, Long documentId) {
        return documents
                .findByIdAndKnowledgeBaseIdAndOwnerName(
                        documentId, knowledgeBaseId, username)
                .orElseThrow(
                        () ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "文档不存在"));
    }

    /** 校验并返回用户实体。 */
    private UserEntity requireUser(String username) {
        return users.findByUsername(username)
                .orElseThrow(
                        () ->
                                new ResponseStatusException(
                                        HttpStatus.UNAUTHORIZED, "用户不存在"));
    }

    /** 清理文档向量，失败仅告警。 */
    private void deleteVectorsQuietly(
            Long knowledgeBaseId, String documentId, String owner) {
        try {
            vectors.deleteDocument(knowledgeBaseId, documentId, owner);
        } catch (Exception error) {
            log.warn(
                    "Milvus 文档向量清理失败，kb={} document={}: {}",
                    knowledgeBaseId,
                    documentId,
                    safeMessage(error));
        }
    }

    /** 清理 MinIO 对象，失败仅告警。 */
    private void deleteObjectQuietly(String objectKey) {
        try {
            storage.delete(objectKey);
        } catch (Exception error) {
            log.warn("MinIO 知识库对象清理失败，key={}: {}", objectKey, safeMessage(error));
        }
    }

    /** 知识库实体转视图对象。 */
    private static KnowledgeBaseView toView(KnowledgeBaseEntity entity) {
        return new KnowledgeBaseView(
                entity.getId(),
                entity.getName(),
                entity.getDescription(),
                entity.getOwnerName(),
                entity.isPrivateKnowledge(),
                entity.getEmbeddingModel(),
                entity.getDimension(),
                entity.getDocumentCount(),
                entity.getChunkCount(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    /** 文档实体转视图对象。 */
    private static DocumentView toView(
            KnowledgeDocumentEntity entity, String knowledgeBaseName) {
        return new DocumentView(
                entity.getId(),
                entity.getKnowledgeBaseId(),
                knowledgeBaseName,
                entity.getName(),
                entity.getMimeType(),
                entity.getSizeBytes(),
                entity.getStatus(),
                entity.isEnabled(),
                entity.getChunkCount(),
                entity.getErrorMessage(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    /** 修剪字符串，空值返回空串。 */
    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    /** 截断字符串到指定长度。 */
    private static String truncate(String value, int max) {
        String text = value == null ? "" : value.trim();
        return text.length() > max ? text.substring(0, max) : text;
    }

    /** 清洗上传文件名，去除路径与非法字符。 */
    private static String safeFileName(String original) {
        String raw = original == null ? "" : original.replace('\\', '/');
        int separator = raw.lastIndexOf('/');
        String value = separator >= 0 ? raw.substring(separator + 1) : raw;
        value = value.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        if (value.isBlank() || ".".equals(value) || "..".equals(value)) {
            value = "document";
        }
        return value.length() > 180 ? value.substring(0, 180) : value;
    }

    /** 提取异常摘要信息。 */
    private static String safeMessage(Exception error) {
        String message = error.getMessage();
        if (message == null || message.isBlank()) return error.getClass().getSimpleName();
        return message.length() > 500 ? message.substring(0, 500) : message;
    }
}

