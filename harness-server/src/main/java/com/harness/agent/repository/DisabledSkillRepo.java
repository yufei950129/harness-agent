package com.harness.agent.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;
import com.harness.agent.entity.DisabledSkillEntity;

/** 禁用技能实体的 JPA 仓储。 */
public interface DisabledSkillRepo extends JpaRepository<DisabledSkillEntity, Long> {

	/** 按名称查询被禁用的技能。 */
    Optional<DisabledSkillEntity> findByName(String name);

	/** 按名称删除禁用记录（启用技能时调用）。 */
    @Transactional
    void deleteByName(String name);
}

