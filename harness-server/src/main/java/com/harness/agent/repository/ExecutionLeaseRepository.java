package com.harness.agent.repository;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.harness.agent.entity.ExecutionLeaseEntity;

/** 执行租约仓储。 */
public interface ExecutionLeaseRepository extends JpaRepository<ExecutionLeaseEntity, String> {

    /** 尝试获取或抢占过期租约。 */
    @Modifying
    @Query(
            value =
                    """
                    INSERT INTO t_execution_leases(lock_key, expires_at, lease_token, updated_at)
                    VALUES (:lockKey, :expiresAt, :leaseToken, now())
                    ON CONFLICT (lock_key) DO UPDATE
                    SET expires_at = :expiresAt, lease_token = :leaseToken, updated_at = now()
                    WHERE t_execution_leases.expires_at <= now()
                    """,
            nativeQuery = true)
    int acquire(
            @Param("lockKey") String lockKey,
            @Param("expiresAt") Instant expiresAt,
            @Param("leaseToken") String leaseToken);

    /** 持有者释放租约。 */
    @Modifying
    @Query(
            value =
                    """
                    DELETE FROM t_execution_leases
                    WHERE lock_key = :lockKey AND lease_token = :leaseToken
                    """,
            nativeQuery = true)
    int release(@Param("lockKey") String lockKey, @Param("leaseToken") String leaseToken);

    /** 持有者续期租约。 */
    @Modifying
    @Query(
            value =
                    """
                    UPDATE t_execution_leases
                    SET expires_at = :expiresAt, updated_at = now()
                    WHERE lock_key = :lockKey AND lease_token = :leaseToken
                    """,
            nativeQuery = true)
    int renew(
            @Param("lockKey") String lockKey,
            @Param("leaseToken") String leaseToken,
            @Param("expiresAt") Instant expiresAt);
}

