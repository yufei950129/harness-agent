package com.harness.agent.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.harness.agent.entity.TrajectoryRecordEntity;

/** 轨迹仓储。 */
public interface TrajectoryRecordRepository extends JpaRepository<TrajectoryRecordEntity, Long> {

    /** 按序号升序返回会话轨迹。 */
    List<TrajectoryRecordEntity> findByNamespaceAndSessionIdOrderBySeqAscIdAsc(
            String namespace, String sessionId);

    /** 按序号升序返回命名空间全部轨迹。 */
    List<TrajectoryRecordEntity> findByNamespaceOrderBySeqAscIdAsc(String namespace);

    /** 删除会话全部轨迹。 */
    void deleteByNamespaceAndSessionId(String namespace, String sessionId);

    /** 判断去重键是否已存在。 */
    boolean existsByNamespaceAndSessionIdAndDedupeKey(
            String namespace, String sessionId, String dedupeKey);

    /** 会话列表只做数据库聚合，避免把全部轨迹正文加载到 JVM 再解析 JSON。 */
    @Query(
            value =
                    """
                    WITH grouped AS (
                        SELECT session_id AS session_id,
                               COUNT(*) FILTER (WHERE type IN ('message', 'turn')) AS message_count,
                               MAX(timestamp) AS updated_at
                        FROM t_trajectory_records
                        WHERE namespace = :namespace
                        GROUP BY session_id
                    )
                    SELECT g.session_id AS "sessionId",
                           g.message_count AS "messageCount",
                           g.updated_at AS "updatedAt",
                           COALESCE(
                               (
                                   SELECT NULLIF(BTRIM(t.data->>'text'), '')
                                   FROM t_trajectory_records t
                                   WHERE t.namespace = :namespace
                                     AND t.session_id = g.session_id
                                     AND t.source = 'user'
                                     AND t.type = 'message'
                                   ORDER BY t.seq ASC, t.id ASC
                                   LIMIT 1
                               ),
                               '(空会话)'
                           ) AS title
                    FROM grouped g
                    ORDER BY g.updated_at DESC
                    """,
            nativeQuery = true)
    List<Object[]> findSessionSummaries(@Param("namespace") String namespace);
}

