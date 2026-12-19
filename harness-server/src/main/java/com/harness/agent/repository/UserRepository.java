package com.harness.agent.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.UserEntity;

/** 用户数据访问仓库。 */
public interface UserRepository extends JpaRepository<UserEntity, Long> {

    /** 按用户名查询。 */
    Optional<UserEntity> findByUsername(String username);

    /** 判断用户名是否已存在。 */
    boolean existsByUsername(String username);
}

