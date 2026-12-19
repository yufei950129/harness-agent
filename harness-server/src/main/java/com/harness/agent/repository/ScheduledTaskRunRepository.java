package com.harness.agent.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.ScheduledTaskRunEntity;

/** 定时任务执行记录的 JPA 仓储。 */
public interface ScheduledTaskRunRepository extends JpaRepository<ScheduledTaskRunEntity, Long> {

	/** 按任务 id 分页查询执行记录，按 id 倒序返回。 */
    Page<ScheduledTaskRunEntity> findByTaskIdOrderByIdDesc(Long taskId, Pageable pageable);
}

