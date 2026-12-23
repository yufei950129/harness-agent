package com.harness.agent.durable;

import com.harness.agent.config.HarnessProperties;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Durable 线程日志膨胀保护。
 *
 * <p>AgentScope 2.1.0-beta2 的 Thread Journal 会保存完整状态快照。异常恢复循环可能在短时间内
 * 生成数千份快照，单线程数据达到数百 MB 后会在后端重启时直接耗尽 JVM 堆。该保护在运行时启动前
 * 和运行期间检查分片数量及逻辑大小；超过阈值的线程视为已损坏，删除其恢复任务与持久化日志，
 * 防止一个异常会话拖垮整个服务。</p>
 */
@Component
@ConditionalOnProperty(prefix = "harness.durable", name = "enabled", havingValue = "true")
public class DurableJournalGuard {

    private static final Logger log = LoggerFactory.getLogger(DurableJournalGuard.class);

    private final JdbcTemplate jdbc;
    private final HarnessProperties properties;
    private final TransactionTemplate transactions;

    public DurableJournalGuard(
            JdbcTemplate jdbc,
            HarnessProperties properties,
            PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.properties = properties;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    /** DurableRuntime 启动前的同步保护，确保异常日志不会阻塞应用启动。 */
    public int cleanupBeforeStartup() {
        Integer removed = transactions.execute(status -> cleanupOversizedThreads());
        return removed == null ? 0 : removed;
    }

    /** 运行期间周期检查，及时终止持续膨胀的日志写入。 */
    @Scheduled(
            fixedDelayString = "${harness.durable.journal-guard-interval-millis:60000}",
            initialDelayString = "${harness.durable.journal-guard-interval-millis:60000}")
    public void scheduledCleanup() {
        try {
            transactions.executeWithoutResult(status -> cleanupOversizedThreads());
        } catch (RuntimeException error) {
            log.warn("Durable journal guard check failed: {}", error.getMessage());
        }
    }

    /** 隔离超过字节数或分片数阈值的线程，避免其再次进入恢复队列。 */
    public int cleanupOversizedThreads() {
        HarnessProperties.Durable config = properties.getDurable();
        if (!config.isJournalGuardEnabled()) return 0;
        long maxBytes = Math.max(32L * 1024L * 1024L, config.getJournalMaxBytes());
        int maxParts = Math.max(500, config.getJournalMaxParts());

        List<OversizedThread> oversized = jdbc.query(
                """
                SELECT record_key,
                       COUNT(*) AS part_count,
                       COALESCE(SUM(pg_column_size(payload)), 0) AS payload_bytes
                  FROM durable_parts
                 WHERE record_key LIKE 'thread:%'
                 GROUP BY record_key
                HAVING COUNT(*) > ? OR COALESCE(SUM(pg_column_size(payload)), 0) > ?
                 ORDER BY payload_bytes DESC
                """,
                (result, row) -> new OversizedThread(
                        result.getString("record_key"),
                        result.getLong("part_count"),
                        result.getLong("payload_bytes")),
                maxParts,
                maxBytes);
        for (OversizedThread thread : oversized) {
            int work = jdbc.update("DELETE FROM durable_work WHERE record_key = ?", thread.recordKey());
            int parts = jdbc.update("DELETE FROM durable_parts WHERE record_key = ?", thread.recordKey());
            int records = jdbc.update("DELETE FROM durable_records WHERE record_key = ?", thread.recordKey());
            log.error(
                    "Quarantined oversized durable thread record={} parts={} payloadBytes={} removedWork={} removedParts={} removedRecords={}",
                    thread.recordKey(),
                    thread.partCount(),
                    thread.payloadBytes(),
                    work,
                    parts,
                    records);
        }
        return oversized.size();
    }

    private record OversizedThread(String recordKey, long partCount, long payloadBytes) {}
}
