package com.harness.agent.service;

import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import com.harness.agent.repository.ExecutionLeaseRepository;

/** 基于 PostgreSQL 租约表的多副本执行协调。 */
public class PostgresTaskExecutionGuard implements TaskExecutionGuard {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(PostgresTaskExecutionGuard.class);

    /** 执行租约仓储。 */
    private final ExecutionLeaseRepository repository;
    /** 独立事务模板，租约操作不并入业务事务。 */
    private final TransactionTemplate transactions;

    /** 注入租约仓储与事务管理器。 */
    public PostgresTaskExecutionGuard(
            ExecutionLeaseRepository repository,
            PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    /** 抢占租约，已有未过期租约时返回 null。 */
    @Override
    public Lease acquire(String lockKey, Duration leaseDuration) {
        Instant expiresAt = Instant.now().plus(leaseDuration);
        String leaseToken = java.util.UUID.randomUUID().toString();
        int updated = transactions.execute(status -> repository.acquire(lockKey, expiresAt, leaseToken));
        return updated == 0 ? null : new Lease(lockKey, leaseToken);
    }

    /** 释放自己的租约。 */
    @Override
    public void release(Lease lease) {
        if (lease == null) {
            return;
        }
        try {
            transactions.execute(
                    status -> repository.release(lease.lockKey(), lease.leaseToken()));
        } catch (DataAccessException e) {
            log.warn("Failed to release execution lease {}", lease.lockKey(), e);
        }
    }

    /** 仅持有租约的副本可以续租。 */
    @Override
    public void renew(Lease lease, Duration leaseDuration) {
        if (lease == null) {
            return;
        }
        try {
            Instant expiresAt = Instant.now().plus(leaseDuration);
            Integer updated =
                    transactions.execute(
                            status ->
                                    repository.renew(
                                            lease.lockKey(),
                                            lease.leaseToken(),
                                            expiresAt));
            if (updated == null || updated == 0) {
                log.warn("Execution lease {} is no longer owned by this replica", lease.lockKey());
            }
        } catch (DataAccessException e) {
            log.warn("Failed to renew execution lease {}", lease.lockKey(), e);
        }
    }
}

