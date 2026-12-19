package com.harness.agent.repository;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harness.agent.spi.SessionSummary;
import com.harness.agent.spi.TrajectoryRecord;
import com.harness.agent.spi.TrajectoryStore;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.dao.DataIntegrityViolationException;
import com.harness.agent.entity.TrajectoryRecordEntity;

/** 基于 PostgreSQL/JPA 的会话轨迹存储。 */
public class JpaTrajectoryStore implements TrajectoryStore {

    /** 轨迹记录仓储。 */
    private final TrajectoryRecordRepository repository;
    /** JSON 序列化器。 */
    private final ObjectMapper mapper = new ObjectMapper();
    /** 缺省序号兜底生成器。 */
    private final AtomicLong fallbackSeq = new AtomicLong();

    /** 注入轨迹记录仓储。 */
    public JpaTrajectoryStore(TrajectoryRecordRepository repository) {
        this.repository = repository;
    }

    /** 追加轨迹记录。 */
    @Override
    public void append(String namespace, TrajectoryRecord record) {
        save(namespace, record, null);
    }

    /** 幂等追加轨迹记录，重复键时返回 false。 */
    @Override
    public boolean appendOnce(String namespace, TrajectoryRecord record, String dedupeKey) {
        if (dedupeKey != null
                && repository.existsByNamespaceAndSessionIdAndDedupeKey(
                        namespace, record.getSessionId(), dedupeKey)) {
            return false;
        }
        try {
            save(namespace, record, dedupeKey);
            return true;
        } catch (DataIntegrityViolationException duplicate) {
            return false;
        }
    }

    /** 保存轨迹记录实体。 */
    private void save(String namespace, TrajectoryRecord record, String dedupeKey) {
        TrajectoryRecordEntity entity = new TrajectoryRecordEntity();
        entity.setNamespace(namespace);
        entity.setSessionId(record.getSessionId());
        entity.setSeq(record.getSeq() == 0 ? fallbackSeq.incrementAndGet() : record.getSeq());
        entity.setTimestamp(record.getTimestamp());
        entity.setSource(record.getSource());
        entity.setType(record.getType());
        entity.setDedupeKey(dedupeKey);
        entity.setData(writeData(record.getData()));
        // saveAndFlush 让唯一键冲突在本方法内抛出，appendOnce 才能按幂等处理；
        // 延迟到外层事务提交会把正常的并发去重变成错误日志。
        repository.saveAndFlush(entity);
    }

    /** 查询指定会话轨迹。 */
    @Override
    public List<TrajectoryRecord> list(String namespace, String sessionId) {
        return repository
                .findByNamespaceAndSessionIdOrderBySeqAscIdAsc(namespace, sessionId)
                .stream()
                .map(this::toRecord)
                .toList();
    }

    /** 从源会话分叉出新的会话。 */
    @Override
    public List<TrajectoryRecord> fork(String namespace, String sourceSessionId, String newSessionId) {
        List<TrajectoryRecord> forked = new ArrayList<>();
        for (TrajectoryRecord record : list(namespace, sourceSessionId)) {
            TrajectoryRecord copy =
                    new TrajectoryRecord(
                            record.getSeq(),
                            record.getTimestamp(),
                            newSessionId,
                            record.getSource(),
                            record.getType(),
                            record.getData());
            append(namespace, copy);
            forked.add(copy);
        }
        return forked;
    }

    /** 汇总用户所有会话。 */
    @Override
    public List<SessionSummary> summaries(String namespace) {
        return repository.findSessionSummaries(namespace).stream()
                .map(
                        row -> {
                            Object[] values = (Object[]) row;
                            return
                                new SessionSummary(
                                        (String) values[0],
                                        shortenTitle((String) values[3]),
                                        ((Number) values[2]).longValue(),
                                        ((Number) values[1]).intValue());
                        })
                .toList();
    }

    /** 删除指定会话轨迹。 */
    @Override
    public void delete(String namespace, String sessionId) {
        repository.deleteByNamespaceAndSessionId(namespace, sessionId);
    }

    /** 实体列表转 SPI 记录列表。 */
    private List<TrajectoryRecord> toRecords(List<TrajectoryRecordEntity> entities) {
        return entities.stream().map(this::toRecord).toList();
    }

    /** 实体转 SPI 记录。 */
    private TrajectoryRecord toRecord(TrajectoryRecordEntity entity) {
        return new TrajectoryRecord(
                entity.getSeq(),
                entity.getTimestamp(),
                entity.getSessionId(),
                entity.getSource(),
                entity.getType(),
                readData(entity.getData()));
    }

    /** 轨迹数据序列化为 JSON 字符串。 */
    private String writeData(Map<String, Object> data) {
        try {
            return mapper.writeValueAsString(data == null ? Map.of() : data);
        } catch (Exception e) {
            return "{}";
        }
    }

    /** 轨迹 JSON 字符串反序列化为 Map。 */
    private Map<String, Object> readData(String data) {
        try {
            return mapper.readValue(
                    data == null || data.isBlank() ? "{}" : data,
                    new TypeReference<LinkedHashMap<String, Object>>() {});
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }

    /** 压缩会话标题用于列表展示。 */
    private static String shortenTitle(String title) {
        String flat = title == null ? "" : title.replaceAll("\\s+", " ").trim();
        if (flat.isEmpty()) return "(空会话)";
        return flat.length() > 40 ? flat.substring(0, 40) + "…" : flat;
    }
}

