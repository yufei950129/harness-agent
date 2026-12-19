package com.harness.agent.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.ChatGroupEntity;

/** 对话分组数据访问仓库。 */
public interface ChatGroupRepository extends JpaRepository<ChatGroupEntity, Long> {

    /** 按用户查询分组，创建时间升序。 */
    List<ChatGroupEntity> findByUsernameOrderByCreatedAtAsc(String username);

    /** 按分组 ID 与用户查询分组。 */
    Optional<ChatGroupEntity> findByGroupIdAndUsername(String groupId, String username);

    /** 判断用户下是否已存在同名分组。 */
    boolean existsByUsernameAndNameIgnoreCase(String username, String name);

    /** 判断用户下除指定分组外是否已存在同名分组。 */
    boolean existsByUsernameAndNameIgnoreCaseAndGroupIdNot(
            String username, String name, String groupId);
}

