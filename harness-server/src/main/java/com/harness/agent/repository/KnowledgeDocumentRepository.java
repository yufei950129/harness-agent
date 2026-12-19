package com.harness.agent.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.harness.agent.entity.DocumentStatus;
import com.harness.agent.entity.KnowledgeDocumentEntity;

/** 知识库文档持久化。 */
public interface KnowledgeDocumentRepository
        extends JpaRepository<KnowledgeDocumentEntity, Long> {

    /** 按知识库与上传人查询文档，创建时间倒序。 */
    List<KnowledgeDocumentEntity> findByKnowledgeBaseIdAndOwnerNameOrderByCreatedAtDesc(
            Long knowledgeBaseId, String ownerName);

    /** 按知识库查询全部文档，创建时间倒序。 */
    List<KnowledgeDocumentEntity> findByKnowledgeBaseIdOrderByCreatedAtDesc(
            Long knowledgeBaseId);

    /** 查询指定上传人知识库中处于某状态且启用的文档。 */
    List<KnowledgeDocumentEntity>
            findByKnowledgeBaseIdAndOwnerNameAndStatusAndEnabledTrueOrderByCreatedAtAsc(
                    Long knowledgeBaseId, String ownerName, DocumentStatus status);

    /** 查询知识库中处于某状态且启用的文档。 */
    List<KnowledgeDocumentEntity>
            findByKnowledgeBaseIdAndStatusAndEnabledTrueOrderByCreatedAtAsc(
                    Long knowledgeBaseId, DocumentStatus status);

    /** 按知识库与上传人分页查询文档。 */
    Page<KnowledgeDocumentEntity> findByKnowledgeBaseIdAndOwnerName(
            Long knowledgeBaseId, String ownerName, Pageable pageable);

    /** 按知识库分页查询文档。 */
    Page<KnowledgeDocumentEntity> findByKnowledgeBaseId(
            Long knowledgeBaseId, Pageable pageable);

    /** 按上传人、知识库与名称关键字分页搜索文档。 */
    @Query(
            """
            select d from KnowledgeDocumentEntity d
             where d.ownerName = :owner
               and (:knowledgeBaseId = 0 or d.knowledgeBaseId = :knowledgeBaseId)
               and (:query = '' or lower(d.name) like lower(concat('%', :query, '%')))
            """)
    Page<KnowledgeDocumentEntity> searchDocuments(
            @Param("owner") String owner,
            @Param("knowledgeBaseId") Long knowledgeBaseId,
            @Param("query") String query,
            Pageable pageable);

    /** 按可见知识库集合、知识库与名称关键字分页搜索文档。 */
    @Query(
            """
            select d from KnowledgeDocumentEntity d
             where d.knowledgeBaseId in :knowledgeBaseIds
               and (:knowledgeBaseId = 0 or d.knowledgeBaseId = :knowledgeBaseId)
               and (:query = '' or lower(d.name) like lower(concat('%', :query, '%')))
            """)
    Page<KnowledgeDocumentEntity> searchAccessibleDocuments(
            @Param("knowledgeBaseIds") List<Long> knowledgeBaseIds,
            @Param("knowledgeBaseId") Long knowledgeBaseId,
            @Param("query") String query,
            Pageable pageable);

    /** 按文档 ID、知识库与上传人查询。 */
    Optional<KnowledgeDocumentEntity> findByIdAndKnowledgeBaseIdAndOwnerName(
            Long id, Long knowledgeBaseId, String ownerName);

    /** 按文档 ID 与知识库查询。 */
    Optional<KnowledgeDocumentEntity> findByIdAndKnowledgeBaseId(
            Long id, Long knowledgeBaseId);

    /** 查询最早进入指定状态的文档，供索引任务领取。 */
    Optional<KnowledgeDocumentEntity> findFirstByStatusOrderByCreatedAtAsc(
            DocumentStatus status);

    /** 查询长时间停留在指定状态的文档，供超时恢复。 */
    List<KnowledgeDocumentEntity> findTop20ByStatusAndStartedAtBeforeOrderByStartedAtAsc(
            DocumentStatus status, Instant before);

    /** 原子领取文档：从期望状态切换到处理中。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            """
            update KnowledgeDocumentEntity d
               set d.status = :next,
                   d.startedAt = :now,
                   d.updatedAt = :now,
                   d.errorMessage = null
             where d.id = :id and d.status = :expected
            """)
    int claim(
            @Param("id") Long id,
            @Param("expected") DocumentStatus expected,
            @Param("next") DocumentStatus next,
            @Param("now") Instant now);

    /** 仅当内容版本未变化时完成索引，避免在线编辑并发保存把旧结果标记为就绪。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            """
            update KnowledgeDocumentEntity d
               set d.status = :ready,
                   d.chunkCount = :chunks,
                   d.errorMessage = null,
                   d.updatedAt = :now,
                   d.completedAt = :now
             where d.id = :id
               and d.status = :processing
               and coalesce(d.sha256, '') = :version
            """)
    int completeIfVersion(
            @Param("id") Long id,
            @Param("processing") DocumentStatus processing,
            @Param("ready") DocumentStatus ready,
            @Param("version") String version,
            @Param("chunks") int chunks,
            @Param("now") Instant now);

    /** 原子标记文档失败并记录错误信息。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            """
            update KnowledgeDocumentEntity d
               set d.status = :next,
                   d.updatedAt = :now,
                   d.errorMessage = :error
             where d.id = :id and d.status = :expected
            """)
    int fail(
            @Param("id") Long id,
            @Param("expected") DocumentStatus expected,
            @Param("next") DocumentStatus next,
            @Param("error") String error,
            @Param("now") Instant now);

    /** 原子重新排队文档并附说明。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            """
            update KnowledgeDocumentEntity d
               set d.status = :next,
                   d.updatedAt = :now,
                   d.errorMessage = :note
             where d.id = :id and d.status = :expected
            """)
    int requeue(
            @Param("id") Long id,
            @Param("expected") DocumentStatus expected,
            @Param("next") DocumentStatus next,
            @Param("note") String note,
            @Param("now") Instant now);
}

