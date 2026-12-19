package com.harness.agent.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.SysUserRoleEntity;

/** 用户角色关联数据访问仓库。 */
public interface SysUserRoleRepository extends JpaRepository<SysUserRoleEntity, Long> {
    /** 按用户查询关联角色。 */
    List<SysUserRoleEntity> findByUserId(Long userId);

    /** 按用户集合查询关联角色。 */
    List<SysUserRoleEntity> findByUserIdIn(Collection<Long> userIds);

    /** 按角色查询关联用户。 */
    List<SysUserRoleEntity> findByRoleId(Long roleId);

    /** 删除用户全部角色关联。 */
    void deleteByUserId(Long userId);

    /** 删除角色全部用户关联。 */
    void deleteByRoleId(Long roleId);
}

