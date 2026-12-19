package com.harness.agent.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.SysMenuEntity;

/** 菜单数据访问仓库。 */
public interface SysMenuRepository extends JpaRepository<SysMenuEntity, Long> {
    /** 按顺序返回全部菜单。 */
    List<SysMenuEntity> findAllByOrderByOrderNumAscIdAsc();

    /** 判断是否存在子菜单。 */
    boolean existsByParentId(Long parentId);

    /** 判断权限标识是否已存在。 */
    boolean existsByPerms(String perms);

    /** 按权限标识查询首个菜单。 */
    Optional<SysMenuEntity> findFirstByPerms(String perms);
}

