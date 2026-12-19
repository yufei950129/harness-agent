package com.harness.agent.repository;

import com.harness.agent.entity.GlobalModelConfigEntity;
import org.springframework.data.jpa.repository.JpaRepository;

/** 统一模型配置数据访问仓库。 */
public interface GlobalModelConfigRepository
        extends JpaRepository<GlobalModelConfigEntity, Long> {}
