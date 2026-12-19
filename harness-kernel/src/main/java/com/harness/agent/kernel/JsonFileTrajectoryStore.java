package com.harness.agent.kernel;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.harness.agent.spi.SessionSummary;
import com.harness.agent.spi.TrajectoryRecord;
import com.harness.agent.spi.TrajectoryStore;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 基于 JSON Lines 文件的会话轨迹存储。
 *
 * <p>每个用户一个目录，每个会话一个 {@code .jsonl} 文件。</p>
 */
public class JsonFileTrajectoryStore implements TrajectoryStore {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(JsonFileTrajectoryStore.class);

    /** 轨迹文件根目录。 */
    private final Path root;
    /** JSON 序列化器。 */
    private final ObjectMapper mapper = new ObjectMapper();

    /** 以根目录构造存储，目录不存在时创建。 */
    public JsonFileTrajectoryStore(Path root) {
        this.root = root;
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create trajectory root: " + root, e);
        }
    }

    /** 追加轨迹记录。 */
    @Override
    public synchronized void append(String namespace, TrajectoryRecord record) {
        try {
            Path file = file(namespace, record.getSessionId());
            Files.createDirectories(file.getParent());
            String line = mapper.writeValueAsString(record) + System.lineSeparator();
            Files.writeString(
                    file,
                    line,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (IOException e) {
            log.warn("Failed to append trajectory record for {}/{}", namespace, record.getSessionId(), e);
        }
    }

    /** 读取指定会话轨迹。 */
    @Override
    public List<TrajectoryRecord> list(String namespace, String sessionId) {
        List<TrajectoryRecord> records = new ArrayList<>();
        Path file = file(namespace, sessionId);
        if (!Files.exists(file)) {
            return records;
        }
        try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
            lines.forEach(
                    line -> {
                        try {
                            records.add(mapper.readValue(line, TrajectoryRecord.class));
                        } catch (IOException e) {
                            log.warn("Skipping unreadable trajectory line for {}/{}", namespace, sessionId, e);
                        }
                    });
        } catch (IOException e) {
            log.warn("Failed to read trajectory for {}/{}", namespace, sessionId, e);
        }
        return records;
    }

    /** 分叉会话轨迹。 */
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
            forked.add(copy);
            append(namespace, copy);
        }
        return forked;
    }

    /** 汇总用户所有会话。 */
    @Override
    public List<SessionSummary> summaries(String namespace) {
        List<SessionSummary> result = new ArrayList<>();
        for (String sessionId : sessionIds(namespace)) {
            List<TrajectoryRecord> records = list(namespace, sessionId);
            long updatedAt = records.isEmpty() ? 0L : records.get(records.size() - 1).getTimestamp();
            result.add(
                    new SessionSummary(sessionId, extractTitle(records), updatedAt, records.size()));
        }
        result.sort((a, b) -> Long.compare(b.updatedAt(), a.updatedAt()));
        return result;
    }

    /** 删除会话轨迹文件。 */
    @Override
    public void delete(String namespace, String sessionId) {
        try {
            Files.deleteIfExists(file(namespace, sessionId));
        } catch (IOException e) {
            log.warn("Failed to delete trajectory for {}/{}", namespace, sessionId, e);
        }
    }

    /** 列出用户目录下的所有会话 ID。 */
    private List<String> sessionIds(String namespace) {
        Path dir = root.resolve(safe(namespace));
        if (!Files.exists(dir)) {
            return List.of();
        }
        try (Stream<Path> paths = Files.list(dir)) {
            return paths.filter(p -> p.getFileName().toString().endsWith(".jsonl"))
                    .map(p -> p.getFileName().toString().replace(".jsonl", ""))
                    .sorted()
                    .toList();
        } catch (IOException e) {
            log.warn("Failed to list trajectory sessions for {}", namespace, e);
            return List.of();
        }
    }

    /** 从轨迹中提取第一条用户消息作为会话标题。 */
    private String extractTitle(List<TrajectoryRecord> records) {
        return records.stream()
                .filter(r -> "user".equals(r.getSource()) && "message".equals(r.getType()))
                .map(r -> r.getData() == null ? null : (String) r.getData().get("text"))
                .filter(t -> t != null && !t.isBlank())
                .findFirst()
                .map(
                        t -> {
                            String flat = t.replaceAll("\\s+", " ").trim();
                            return flat.length() > 40 ? flat.substring(0, 40) + "…" : flat;
                        })
                .orElse("(空会话)");
    }

    /** 计算轨迹文件路径。 */
    private Path file(String namespace, String sessionId) {
        return root.resolve(safe(namespace)).resolve(safe(sessionId) + ".jsonl");
    }

    /** 清理路径片段中的不安全字符。 */
    private String safe(String value) {
        return value == null ? "_" : value.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
