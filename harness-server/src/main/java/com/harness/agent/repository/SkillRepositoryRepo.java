package com.harness.agent.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.SkillRepositoryEntity;

/** 技能仓库实体的 JPA 仓储。 */
public interface SkillRepositoryRepo extends JpaRepository<SkillRepositoryEntity, Long> {

	/** 按 id 升序查询全部技能仓库。 */
    List<SkillRepositoryEntity> findAllByOrderByIdAsc();
}

