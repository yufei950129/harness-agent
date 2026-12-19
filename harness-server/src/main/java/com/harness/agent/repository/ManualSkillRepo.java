package com.harness.agent.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.ManualSkillEntity;

/** 手动技能的 PostgreSQL 仓储。 */
public interface ManualSkillRepo extends JpaRepository<ManualSkillEntity, Long> {

    /** 按 ID 升序返回全部手动技能。 */
    List<ManualSkillEntity> findAllByOrderByIdAsc();

    /** 判断技能名称是否已存在（忽略大小写）。 */
    boolean existsByNameIgnoreCase(String name);

    /** 按名称查询手动技能（忽略大小写）。 */
    Optional<ManualSkillEntity> findByNameIgnoreCase(String name);
}

