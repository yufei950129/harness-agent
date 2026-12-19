package com.harness.agent.spi;

import java.util.List;

/**
 * 追加式文件变更日志存储接口。
 *
 * <p>数据按“用户命名空间 + 会话 ID”隔离，是审查面板的数据来源。</p>
 */
public interface FileChangeStore {

    /** 追加一条文件变更记录。 */
    void append(String namespace, String sessionId, FileChange change);

    /** 查询指定会话的全部文件变更。 */
    List<FileChange> list(String namespace, String sessionId);

    /** 删除指定会话的文件变更日志。 */
    void delete(String namespace, String sessionId);
}
