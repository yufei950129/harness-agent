package com.harness.agent.repository;

import com.harness.agent.entity.MyDocumentEntity;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** 个人文档库数据访问。所有会话内查询都必须同时限定所有者。 */
public interface MyDocumentRepository extends JpaRepository<MyDocumentEntity, String> {

    Page<MyDocumentEntity> findByOwnerUsername(String ownerUsername, Pageable pageable);

    Page<MyDocumentEntity> findByOwnerUsernameAndNameContainingIgnoreCase(
            String ownerUsername, String name, Pageable pageable);

    /** 按名称与来源分页筛选；兼容尚未回填 sourceType 的历史记录。 */
    @Query(
            """
            select d from MyDocumentEntity d
             where d.ownerUsername = :owner
               and (:query = '' or lower(d.name) like lower(concat('%', :query, '%')))
               and (
                    :source = 'AGENT'
                    and (d.sourceType = 'AGENT' or (d.sourceType is null and d.sourceArtifactId is not null))
                    or :source = 'LOCAL_UPLOAD'
                    and (d.sourceType = 'LOCAL_UPLOAD' or (d.sourceType is null and d.sourceArtifactId is null))
               )
            """)
    Page<MyDocumentEntity> searchBySource(
            @Param("owner") String owner,
            @Param("query") String query,
            @Param("source") String source,
            Pageable pageable);

    Optional<MyDocumentEntity> findByIdAndOwnerUsername(String id, String ownerUsername);
}
