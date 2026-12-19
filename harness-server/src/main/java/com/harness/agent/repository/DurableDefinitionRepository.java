package com.harness.agent.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.DurableDefinitionEntity;

/** Durable Agent 定义快照仓储。 */
public interface DurableDefinitionRepository
        extends JpaRepository<DurableDefinitionEntity, String> {}

