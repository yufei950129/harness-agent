package com.harness.agent.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.FileChangeEntity;

/** 文件变更仓储。 */
public interface FileChangeEntityRepository extends JpaRepository<FileChangeEntity, Long> {

    /** 按序号升序返回会话的全部变更记录。 */
    List<FileChangeEntity> findByNamespaceAndSessionIdOrderBySeqAscIdAsc(
            String namespace, String sessionId);

    /** 删除会话的全部变更记录。 */
    void deleteByNamespaceAndSessionId(String namespace, String sessionId);

    /**
     * 按产物 ID 查询最新一条记录。
     *
     * <p>兼容旧版本曾经复用 artifactId 追加刷新记录的重复数据，不能假设历史表里一定只有一行。
     */
    Optional<FileChangeEntity> findFirstByNamespaceAndSessionIdAndArtifactIdOrderBySeqDescIdDesc(
            String namespace, String sessionId, String artifactId);

    /** 按主键与归属查询变更记录。 */
    Optional<FileChangeEntity> findByIdAndNamespaceAndSessionId(
            Long id, String namespace, String sessionId);
}

