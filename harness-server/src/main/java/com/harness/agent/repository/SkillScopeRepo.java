package com.harness.agent.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.SkillScopeEntity;

/** 技能应用范围仓储。 */
public interface SkillScopeRepo extends JpaRepository<SkillScopeEntity, String> {}

