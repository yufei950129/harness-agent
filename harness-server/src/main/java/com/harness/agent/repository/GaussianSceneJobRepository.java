package com.harness.agent.repository;

import com.harness.agent.entity.GaussianSceneJobEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** 3DGS 视频生成任务仓库。 */
public interface GaussianSceneJobRepository extends JpaRepository<GaussianSceneJobEntity, String> {
    List<GaussianSceneJobEntity> findAllByOrderByCreatedAtDesc();

    List<GaussianSceneJobEntity> findByStatusOrderByCreatedAtAsc(String status);
}
