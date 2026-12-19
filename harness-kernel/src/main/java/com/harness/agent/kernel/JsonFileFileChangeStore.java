package com.harness.agent.kernel;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.harness.agent.spi.FileChange;
import com.harness.agent.spi.FileChangeStore;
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
 * 基于 JSON Lines 文件的文件变更存储。
 *
 * <p>每个用户一个目录，每个会话一个 {@code .jsonl} 文件。</p>
 */
public class JsonFileFileChangeStore implements FileChangeStore {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(JsonFileFileChangeStore.class);

    /** 变更文件根目录。 */
    private final Path root;
    /** JSON 序列化器。 */
    private final ObjectMapper mapper = new ObjectMapper();

    /** 以根目录构造存储，目录不存在时创建。 */
    public JsonFileFileChangeStore(Path root) {
        this.root = root;
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create change root: " + root, e);
        }
    }

    /** 追加一条变更记录，使用同步锁避免并发写同一文件。 */
    @Override
    public synchronized void append(String namespace, String sessionId, FileChange change) {
        try {
            Path file = file(namespace, sessionId);
            Files.createDirectories(file.getParent());
            String line = mapper.writeValueAsString(change) + System.lineSeparator();
            Files.writeString(
                    file,
                    line,
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (IOException e) {
            log.warn("Failed to append file change for {}/{}", namespace, sessionId, e);
        }
    }

    /** 读取并反序列化指定会话的全部变更。 */
    @Override
    public List<FileChange> list(String namespace, String sessionId) {
        List<FileChange> changes = new ArrayList<>();
        Path file = file(namespace, sessionId);
        if (!Files.exists(file)) {
            return changes;
        }
        try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
            lines.forEach(
                    line -> {
                        try {
                            changes.add(mapper.readValue(line, FileChange.class));
                        } catch (IOException e) {
                            log.warn("Skipping unreadable change line for {}/{}", namespace, sessionId, e);
                        }
                    });
        } catch (IOException e) {
            log.warn("Failed to read changes for {}/{}", namespace, sessionId, e);
        }
        return changes;
    }

    /** 删除指定会话的变更文件。 */
    @Override
    public void delete(String namespace, String sessionId) {
        try {
            Files.deleteIfExists(file(namespace, sessionId));
        } catch (IOException e) {
            log.warn("Failed to delete changes for {}/{}", namespace, sessionId, e);
        }
    }

    /** 计算变更文件路径。 */
    private Path file(String namespace, String sessionId) {
        return root.resolve(safe(namespace)).resolve(safe(sessionId) + ".jsonl");
    }

    /** 清理路径片段中的不安全字符。 */
    private String safe(String value) {
        return value == null ? "_" : value.replaceAll("[^a-zA-Z0-9._-]", "_");
    }
}
