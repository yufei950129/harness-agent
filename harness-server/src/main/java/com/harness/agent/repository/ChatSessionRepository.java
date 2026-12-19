package com.harness.agent.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import com.harness.agent.entity.ChatSessionEntity;

/** 会话数据访问仓库。 */
public interface ChatSessionRepository extends JpaRepository<ChatSessionEntity, Long> {

    /** 按会话 ID 和用户名查询。 */
    Optional<ChatSessionEntity> findBySessionIdAndUsername(String sessionId, String username);

    /** 按会话 ID 查询，用于从沙箱运行上下文恢复真实归属用户。 */
    Optional<ChatSessionEntity> findBySessionId(String sessionId);

    /** 查询某用户位于指定工作区的会话。 */
    List<ChatSessionEntity> findByUsernameAndWorkspaceDir(String username, String workspaceDir);
}

