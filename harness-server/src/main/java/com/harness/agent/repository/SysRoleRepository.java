package com.harness.agent.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.SysRoleEntity;

/** 角色数据访问仓库。 */
public interface SysRoleRepository extends JpaRepository<SysRoleEntity, Long> {
    /** 按排序值返回全部角色。 */
    List<SysRoleEntity> findAllByOrderByRoleSortAscIdAsc();

    /** 判断角色标识是否已存在。 */
    boolean existsByRoleKey(String roleKey);

    /** 判断除指定角色外角色标识是否已存在。 */
    boolean existsByRoleKeyAndIdNot(String roleKey, Long id);
}

