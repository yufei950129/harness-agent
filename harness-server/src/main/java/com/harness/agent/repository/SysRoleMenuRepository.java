package com.harness.agent.repository;

import java.util.List;
import java.util.Collection;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.SysRoleMenuEntity;

/** 角色菜单关联数据访问仓库。 */
public interface SysRoleMenuRepository extends JpaRepository<SysRoleMenuEntity, Long> {
    /** 按角色查询关联菜单。 */
    List<SysRoleMenuEntity> findByRoleId(Long roleId);

    /** 按角色集合查询关联菜单。 */
    List<SysRoleMenuEntity> findByRoleIdIn(Collection<Long> roleIds);

    /** 删除角色全部菜单关联。 */
    void deleteByRoleId(Long roleId);

    /** 删除菜单全部角色关联。 */
    void deleteByMenuId(Long menuId);
}

