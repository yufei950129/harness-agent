package com.harness.agent.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.SysDeptEntity;

/** 部门数据访问仓库。 */
public interface SysDeptRepository extends JpaRepository<SysDeptEntity, Long> {
    /** 按顺序返回全部部门。 */
    List<SysDeptEntity> findAllByOrderByOrderNumAscIdAsc();

    /** 判断是否存在子部门。 */
    boolean existsByParentId(Long parentId);
}

