package com.harness.agent.repository;

import com.harness.agent.entity.DigitalHumanProfileEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** 数字人配置仓库。 */
public interface DigitalHumanProfileRepository extends JpaRepository<DigitalHumanProfileEntity, Long> {

    List<DigitalHumanProfileEntity> findAllByOrderBySortOrderAscIdAsc();

    List<DigitalHumanProfileEntity> findAllByDefaultProfileTrue();

    Optional<DigitalHumanProfileEntity>
            findFirstByEnabledTrueAndDefaultProfileTrueOrderBySortOrderAscIdAsc();

    List<DigitalHumanProfileEntity> findAllByAvatarId(String avatarId);
}
