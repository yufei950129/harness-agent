package com.harness.agent.spi;

/**
 * 智能体一次文件变更记录。
 *
 * <p>用于右侧“审查”面板展示 diff：{@code seq} 是递增序号，{@code diff} 是统一 diff 文本，
 * {@code added}/{@code removed} 分别是增加和删除的行数。</p>
 */
public record FileChange(
        long seq,
        long timestamp,
        String path,
        String diff,
        int added,
        int removed,
        String artifactId,
        String objectKey,
        long sizeBytes,
        String sha256) {

    /** 兼容代码改动记录。 */
    public FileChange(long seq, long timestamp, String path, String diff, int added, int removed) {
        this(seq, timestamp, path, diff, added, removed, null, null, 0, null);
    }

    /** 判断是否为已存入对象存储的产物变更。 */
    public boolean isStoredArtifact() {
        return artifactId != null && !artifactId.isBlank()
                && objectKey != null && !objectKey.isBlank();
    }
}
