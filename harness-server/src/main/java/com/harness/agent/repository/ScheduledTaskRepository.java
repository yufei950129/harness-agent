package com.harness.agent.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.ScheduledTaskEntity;

/** 定时任务实体的 JPA 仓储。 */
public interface ScheduledTaskRepository extends JpaRepository<ScheduledTaskEntity, Long> {

	/** 按用户名查询任务，按 id 倒序返回。 */
    List<ScheduledTaskEntity> findByUsernameOrderByIdDesc(String username);

	/** 查询全部启用中的任务。 */
    List<ScheduledTaskEntity> findByEnabledTrue();

	/** 按 id 与用户名查询单个任务。 */
    Optional<ScheduledTaskEntity> findByIdAndUsername(Long id, String username);
}

