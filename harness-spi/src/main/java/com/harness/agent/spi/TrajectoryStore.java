package com.harness.agent.spi;

import java.util.List;

/**
 * 追加式会话轨迹存储接口。
 *
 * <p>是会话恢复、分叉和回放的唯一数据来源。</p>
 */
public interface TrajectoryStore {

    /** 追加一条轨迹记录。 */
    void append(String namespace, TrajectoryRecord record);

    /** 追加一条可去重轨迹；默认实现仅追加，支持幂等存储的实现应覆盖该方法。 */
    default boolean appendOnce(String namespace, TrajectoryRecord record, String dedupeKey) {
        append(namespace, record);
        return true;
    }

    /** 查询指定会话的轨迹。 */
    List<TrajectoryRecord> list(String namespace, String sessionId);

    /** 从源会话分叉出新的会话。 */
    List<TrajectoryRecord> fork(String namespace, String sourceSessionId, String newSessionId);

    /** 返回用户所有会话的摘要列表。 */
    List<SessionSummary> summaries(String namespace);

    /** 删除指定会话轨迹。 */
    void delete(String namespace, String sessionId);
}
