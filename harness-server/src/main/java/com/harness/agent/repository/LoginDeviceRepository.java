package com.harness.agent.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import com.harness.agent.entity.LoginDeviceEntity;

/** 登录设备记录数据访问。 */
public interface LoginDeviceRepository extends JpaRepository<LoginDeviceEntity, Long> {

    /** 按用户 ID 分页查询登录设备，登录时间倒序。 */
    Page<LoginDeviceEntity> findByUserIdOrderByLoginTimeDesc(Long userId, Pageable pageable);
}

