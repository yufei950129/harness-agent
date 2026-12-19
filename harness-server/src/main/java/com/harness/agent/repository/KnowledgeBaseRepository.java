package com.harness.agent.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.harness.agent.entity.KnowledgeBaseEntity;

/** 知识库持久化。 */
public interface KnowledgeBaseRepository extends JpaRepository<KnowledgeBaseEntity, Long> {

    /** 按创建人查询知识库，更新时间倒序。 */
    List<KnowledgeBaseEntity> findByOwnerNameOrderByUpdatedAtDesc(String ownerName);

    /** 查询全部公开知识库，更新时间倒序。 */
    List<KnowledgeBaseEntity> findByPrivateKnowledgeFalseOrderByUpdatedAtDesc();

    /** 按 ID 与创建人查询知识库。 */
    Optional<KnowledgeBaseEntity> findByIdAndOwnerName(Long id, String ownerName);

    /** 判断同一创建人下知识库名称是否已存在。 */
    boolean existsByOwnerNameAndName(String ownerName, String name);

    /** 原子调整知识库的文档数与分块数统计。 */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            """
            update KnowledgeBaseEntity k
               set k.documentCount = k.documentCount + :documentDelta,
                   k.chunkCount = k.chunkCount + :chunkDelta,
                   k.updatedAt = :now
             where k.id = :id and k.ownerName = :owner
            """)
    int adjustCounts(
            @Param("id") Long id,
            @Param("owner") String owner,
            @Param("documentDelta") int documentDelta,
            @Param("chunkDelta") int chunkDelta,
            @Param("now") Instant now);
}

