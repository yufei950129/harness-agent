package com.harness.agent.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.ManualSkillResourceEntity;

/** 手动技能附属资源仓储。 */
public interface ManualSkillResourceRepo
        extends JpaRepository<ManualSkillResourceEntity, Long> {

    /** 按技能名称查询资源，路径升序。 */
    List<ManualSkillResourceEntity> findBySkillNameOrderByPathAsc(String skillName);

    /** 按技能名称与路径查询资源。 */
    Optional<ManualSkillResourceEntity> findBySkillNameAndPath(String skillName, String path);

    /** 删除技能的全部资源。 */
    void deleteBySkillName(String skillName);

    /** 删除技能指定路径的资源。 */
    void deleteBySkillNameAndPathIn(String skillName, Collection<String> paths);
}

