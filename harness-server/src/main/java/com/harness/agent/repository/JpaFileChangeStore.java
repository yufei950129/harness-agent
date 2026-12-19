package com.harness.agent.repository;

import com.harness.agent.spi.FileChange;
import com.harness.agent.spi.FileChangeStore;
import java.util.List;
import com.harness.agent.entity.FileChangeEntity;

/** 基于 PostgreSQL/JPA 的文件变更存储。 */
public class JpaFileChangeStore implements FileChangeStore {

    /** 文件变更仓储。 */
    private final FileChangeEntityRepository repository;

    /** 注入文件变更仓储。 */
    public JpaFileChangeStore(FileChangeEntityRepository repository) {
        this.repository = repository;
    }

    /** 追加一条文件变更记录。 */
    @Override
    public void append(String namespace, String sessionId, FileChange change) {
        FileChangeEntity entity = new FileChangeEntity();
        entity.setNamespace(namespace);
        entity.setSessionId(sessionId);
        entity.setSeq(change.seq());
        entity.setTimestamp(change.timestamp());
        entity.setPath(change.path());
        entity.setDiff(change.diff());
        entity.setAdded(change.added());
        entity.setRemoved(change.removed());
        entity.setArtifactId(change.artifactId());
        entity.setObjectKey(change.objectKey());
        entity.setSizeBytes(change.sizeBytes());
        entity.setSha256(change.sha256());
        repository.save(entity);
    }

    /** 查询指定会话的全部文件变更。 */
    @Override
    public List<FileChange> list(String namespace, String sessionId) {
        return repository
                .findByNamespaceAndSessionIdOrderBySeqAscIdAsc(namespace, sessionId)
                .stream()
                .map(this::toRecord)
                .toList();
    }

    /** 实体转 SPI 记录；旧数据补 legacy 产物 ID。 */
    private FileChange toRecord(FileChangeEntity entity) {
        String artifactId = entity.getArtifactId();
        if ((artifactId == null || artifactId.isBlank())
                && entity.getObjectKey() == null
                && (entity.getDiff() == null || entity.getDiff().isBlank())
                && entity.getId() != null) {
            artifactId = "legacy-" + entity.getId();
        }
        return new FileChange(
                entity.getSeq(),
                entity.getTimestamp(),
                entity.getPath(),
                entity.getDiff(),
                entity.getAdded(),
                entity.getRemoved(),
                artifactId,
                entity.getObjectKey(),
                entity.getSizeBytes() == null ? 0L : entity.getSizeBytes(),
                entity.getSha256());
    }

    /** 删除指定会话的文件变更日志。 */
    @Override
    public void delete(String namespace, String sessionId) {
        repository.deleteByNamespaceAndSessionId(namespace, sessionId);
    }
}

