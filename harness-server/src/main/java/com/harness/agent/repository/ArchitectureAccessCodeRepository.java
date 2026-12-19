package com.harness.agent.repository;

import com.harness.agent.entity.ArchitectureAccessCodeEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** 架构图授权码仓库。 */
public interface ArchitectureAccessCodeRepository
        extends JpaRepository<ArchitectureAccessCodeEntity, Long> {

    Optional<ArchitectureAccessCodeEntity> findByCode(String code);

    boolean existsByCode(String code);

    List<ArchitectureAccessCodeEntity> findAllByOrderByCreatedAtDescIdDesc();
}
