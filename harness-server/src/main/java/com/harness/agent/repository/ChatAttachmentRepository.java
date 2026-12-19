package com.harness.agent.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.ChatAttachmentEntity;

/** 聊天附件数据访问仓库。 */
public interface ChatAttachmentRepository extends JpaRepository<ChatAttachmentEntity, Long> {
    /** 按附件 ID、用户与会话查询附件。 */
    Optional<ChatAttachmentEntity> findByAttachmentIdAndUsernameAndSessionId(
            String attachmentId, String username, String sessionId);

    /** 按用户与会话查询附件列表。 */
    List<ChatAttachmentEntity> findByUsernameAndSessionId(String username, String sessionId);
}

