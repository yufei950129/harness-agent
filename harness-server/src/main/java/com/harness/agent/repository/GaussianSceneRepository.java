package com.harness.agent.repository;

import com.harness.agent.entity.GaussianSceneEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** 3D 高斯泼溅场景元数据仓库。 */
public interface GaussianSceneRepository extends JpaRepository<GaussianSceneEntity, String> {
    List<GaussianSceneEntity> findAllByOrderBySortOrderAscUpdatedAtDesc();

    List<GaussianSceneEntity> findByStatusAndEnabledTrueOrderBySortOrderAscUpdatedAtDesc(String status);
}
