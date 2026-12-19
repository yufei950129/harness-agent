package com.harness.agent.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.CustomAgentEntity;

/** 自定义智能体数据访问仓库。 */
public interface CustomAgentRepo extends JpaRepository<CustomAgentEntity, Long> {

    /** 按 ID 升序返回全部智能体。 */
    List<CustomAgentEntity> findAllByOrderByIdAsc();

    /** 按名称查询智能体。 */
    Optional<CustomAgentEntity> findByName(String name);
}

