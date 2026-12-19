package com.harness.agent.service;

import java.time.Duration;

/** 多副本执行协调接口。 */
public interface TaskExecutionGuard {

    /**
     * 获取执行租约。
     *
     * @return 租约令牌；获取失败时返回 null。
     */
    Lease acquire(String lockKey, Duration leaseDuration);

    /** 释放执行租约。 */
    void release(Lease lease);

    /** 续租，避免长时间运行的任务被其他副本重复接管。 */
    void renew(Lease lease, Duration leaseDuration);

    /** 执行租约令牌。 */
    record Lease(String lockKey, String leaseToken) {}
}
