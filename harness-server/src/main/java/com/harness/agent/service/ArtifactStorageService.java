package com.harness.agent.service;

import com.harness.agent.config.StorageProperties;
import io.agentscope.harness.agent.sandbox.snapshot.RemoteSnapshotClient;
import io.minio.BucketExistsArgs;
import io.minio.GetObjectArgs;
import io.minio.GetObjectResponse;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.StatObjectArgs;
import io.minio.StatObjectResponse;
import java.io.IOException;
import java.io.InputStream;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.DigestInputStream;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** MinIO 产物与快照对象存储。 */
@Service
public class ArtifactStorageService {

    /** 对象存储配置。 */
    private final StorageProperties properties;
    /** MinIO 客户端。 */
    private final MinioClient client;
    /** 存储桶是否已就绪。 */
    private volatile boolean bucketReady;

    /** 注入对象存储配置并构建 MinIO 客户端。 */
    public ArtifactStorageService(StorageProperties properties) {
        this.properties = properties;
        this.client =
                MinioClient.builder()
                        .endpoint(properties.getEndpoint())
                        .credentials(properties.getAccessKey(), properties.getSecretKey())
                        .build();
    }

    /** 新产物上传结果。 */
    public record StoredObject(
            String artifactId,
            String objectKey,
            long size,
            String sha256,
            String contentType) {}

    /** 上传本地文件为当前会话的私有产物对象。 */
    public StoredObject storeArtifact(
            String username,
            String sessionId,
            String logicalPath,
            Path file,
            String artifactId) {
        ensureBucket();
        String id = artifactId == null || artifactId.isBlank()
                ? UUID.randomUUID().toString()
                : artifactId;
        String fileName = safeSegment(file.getFileName().toString());
        String objectKey =
                "artifacts/"
                        + safeSegment(username)
                        + "/"
                        + safeSegment(sessionId)
                        + "/"
                        + safeSegment(id)
                        + "/"
                        + fileName;
        try {
            long size = Files.size(file);
            String contentType = Files.probeContentType(file);
            if (contentType == null || contentType.isBlank()) {
                contentType = "application/octet-stream";
            }
            try (InputStream input = Files.newInputStream(file)) {
                client.putObject(
                        PutObjectArgs.builder()
                                .bucket(bucket())
                                .object(objectKey)
                                .stream(input, size, -1)
                                .contentType(contentType)
                                .build());
            }
            return new StoredObject(id, objectKey, size, sha256(file), contentType);
        } catch (Exception error) {
            throw new IllegalStateException(
                    "上传产物到 MinIO 失败：" + safeMessage(logicalPath, error), error);
        }
    }

    /** 上传用户附件；文件本体只保存在 MinIO。 */
    public StoredObject storeAttachment(
            String username,
            String sessionId,
            String originalName,
            Path file,
            String attachmentId,
            String suppliedMimeType) {
        ensureBucket();
        String id = attachmentId == null || attachmentId.isBlank()
                ? UUID.randomUUID().toString()
                : attachmentId;
        String fileName = safeSegment(originalName);
        String objectKey =
                "attachments/"
                        + safeSegment(username)
                        + "/"
                        + safeSegment(sessionId)
                        + "/"
                        + safeSegment(id)
                        + "/"
                        + fileName;
        try {
            long size = Files.size(file);
            String contentType = suppliedMimeType;
            if (contentType == null || contentType.isBlank()) {
                contentType = Files.probeContentType(file);
            }
            if (contentType == null || contentType.isBlank()) {
                contentType = "application/octet-stream";
            }
            try (InputStream input = Files.newInputStream(file)) {
                client.putObject(
                        PutObjectArgs.builder()
                                .bucket(bucket())
                                .object(objectKey)
                                .stream(input, size, -1)
                                .contentType(contentType)
                                .build());
            }
            return new StoredObject(id, objectKey, size, sha256(file), contentType);
        } catch (Exception error) {
            throw new IllegalStateException("上传附件到 MinIO 失败：" + error.getMessage(), error);
        }
    }

    /** 把知识库原始文档存进 MinIO；数据库只保存对象键与元数据。 */
    public StoredObject storeKnowledgeDocument(
            String username,
            Long knowledgeBaseId,
            String documentId,
            String originalName,
            Path file,
            String suppliedMimeType) {
        ensureBucket();
        String fileName = safeSegment(originalName);
        String objectKey =
                "knowledge-bases/"
                        + safeSegment(username)
                        + "/"
                        + safeSegment(String.valueOf(knowledgeBaseId))
                        + "/"
                        + safeSegment(documentId)
                        + "/"
                        + fileName;
        try {
            long size = Files.size(file);
            String contentType = suppliedMimeType;
            if (contentType == null || contentType.isBlank()) {
                contentType = Files.probeContentType(file);
            }
            if (contentType == null || contentType.isBlank()) {
                contentType = "application/octet-stream";
            }
            try (InputStream input = Files.newInputStream(file)) {
                client.putObject(
                        PutObjectArgs.builder()
                                .bucket(bucket())
                                .object(objectKey)
                                .stream(input, size, -1)
                                .contentType(contentType)
                                .build());
            }
            return new StoredObject(
                    documentId, objectKey, size, sha256(file), contentType);
        } catch (Exception error) {
            throw new IllegalStateException("上传知识库文档到 MinIO 失败：" + error.getMessage(), error);
        }
    }

    /** 把聊天产物复制到当前用户的个人文档目录，返回独立副本的对象信息。 */
    public StoredObject copyArtifactToMyDocument(
            String username,
            String documentId,
            String fileName,
            String sourceObjectKey,
            String suppliedMimeType) {
        ensureBucket();
        String safeFileName = safeSegment(fileName);
        String objectKey =
                "my-documents/"
                        + safeSegment(username)
                        + "/"
                        + safeSegment(documentId)
                        + "/"
                        + safeFileName;
        try {
            StatObjectResponse sourceStat =
                    client.statObject(
                            StatObjectArgs.builder()
                                    .bucket(bucket())
                                    .object(sourceObjectKey)
                                    .build());
            String contentType = suppliedMimeType;
            if (contentType == null || contentType.isBlank()) {
                contentType = sourceStat.contentType();
            }
            if (contentType == null || contentType.isBlank()) {
                contentType = "application/octet-stream";
            }
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long size;
            try (InputStream raw = open(sourceObjectKey);
                    DigestInputStream input = new DigestInputStream(raw, digest)) {
                client.putObject(
                        PutObjectArgs.builder()
                                .bucket(bucket())
                                .object(objectKey)
                                .stream(input, sourceStat.size(), -1)
                                .contentType(contentType)
                                .build());
                size = sourceStat.size();
            }
            return new StoredObject(
                    documentId, objectKey, size, hex(digest.digest()), contentType);
        } catch (Exception error) {
            throw new IllegalStateException(
                    "保存个人文档到 MinIO 失败：" + error.getMessage(), error);
        }
    }

    /** 上传用户本地文档到个人文档目录。 */
    public StoredObject storeMyDocument(
            String username,
            String documentId,
            String originalName,
            Path file,
            String suppliedMimeType) {
        ensureBucket();
        String fileName = safeSegment(originalName);
        String objectKey =
                "my-documents/"
                        + safeSegment(username)
                        + "/"
                        + safeSegment(documentId)
                        + "/"
                        + fileName;
        try {
            long size = Files.size(file);
            String contentType = suppliedMimeType;
            if (contentType == null || contentType.isBlank()) {
                contentType = Files.probeContentType(file);
            }
            if (contentType == null || contentType.isBlank()) {
                contentType = "application/octet-stream";
            }
            try (InputStream input = Files.newInputStream(file)) {
                client.putObject(
                        PutObjectArgs.builder()
                                .bucket(bucket())
                                .object(objectKey)
                                .stream(input, size, -1)
                                .contentType(contentType)
                                .build());
            }
            return new StoredObject(documentId, objectKey, size, sha256(file), contentType);
        } catch (Exception error) {
            throw new IllegalStateException("上传个人文档到 MinIO 失败：" + error.getMessage(), error);
        }
    }

    /** 上传 3D 高斯泼溅场景资源；数据库只保存对象键和展示元数据。 */
    public StoredObject storeGaussianScene(
            String sceneId,
            String version,
            String originalName,
            Path file,
            String suppliedMimeType) {
        ensureBucket();
        String fileName = safeSegment(originalName);
        String objectKey =
                "gaussian-scenes/"
                        + safeSegment(sceneId)
                        + "/"
                        + safeSegment(version)
                        + "/"
                        + fileName;
        try {
            long size = Files.size(file);
            String contentType = suppliedMimeType;
            if (contentType == null || contentType.isBlank()) {
                contentType = "application/octet-stream";
            }
            try (InputStream input = Files.newInputStream(file)) {
                client.putObject(
                        PutObjectArgs.builder()
                                .bucket(bucket())
                                .object(objectKey)
                                .stream(input, size, -1)
                                .contentType(contentType)
                                .build());
            }
            return new StoredObject(sceneId, objectKey, size, sha256(file), contentType);
        } catch (Exception error) {
            throw new IllegalStateException(
                    "上传 3D 场景资源到 MinIO 失败：" + error.getMessage(), error);
        }
    }

    /** 打开对象流；调用方负责关闭。 */
    public GetObjectResponse open(String objectKey) {
        ensureBucket();
        try {
            return client.getObject(
                    GetObjectArgs.builder().bucket(bucket()).object(objectKey).build());
        } catch (Exception error) {
            throw new IllegalStateException("读取对象失败：" + error.getMessage(), error);
        }
    }

    /** 用在线编辑后的完整内容原子替换现有产物或个人文档对象，对象键保持不变。 */
    public StoredObject replaceArtifactObject(
            String objectKey, byte[] content, String contentType) {
        ensureBucket();
        String effectiveType =
                contentType == null || contentType.isBlank()
                        ? "application/octet-stream"
                        : contentType;
        try {
            client.putObject(
                    PutObjectArgs.builder()
                            .bucket(bucket())
                            .object(objectKey)
                            .stream(new ByteArrayInputStream(content), content.length, -1)
                            .contentType(effectiveType)
                            .build());
            return new StoredObject(
                    null, objectKey, content.length, sha256(content), effectiveType);
        } catch (Exception error) {
            throw new IllegalStateException("更新在线编辑产物失败：" + error.getMessage(), error);
        }
    }

    /** 查询对象元数据。 */
    public StatObjectResponse stat(String objectKey) {
        ensureBucket();
        try {
            return client.statObject(
                    StatObjectArgs.builder().bucket(bucket()).object(objectKey).build());
        } catch (Exception error) {
            throw new IllegalStateException("读取对象元数据失败：" + error.getMessage(), error);
        }
    }

    /** 删除对象。 */
    public void delete(String objectKey) {
        if (objectKey == null || objectKey.isBlank()) return;
        ensureBucket();
        try {
            client.removeObject(
                    RemoveObjectArgs.builder().bucket(bucket()).object(objectKey).build());
        } catch (Exception error) {
            throw new IllegalStateException("删除对象失败：" + error.getMessage(), error);
        }
    }

    /** 供 AgentScope 使用的 MinIO 快照客户端。 */
    public RemoteSnapshotClient snapshotClient() {
        return new RemoteSnapshotClient() {
            @Override
            public void upload(String snapshotId, InputStream input) {
                ensureBucket();
                try {
                    client.putObject(
                            PutObjectArgs.builder()
                                    .bucket(bucket())
                                    .object(snapshotKey(snapshotId))
                                    .stream(input, -1, 10L * 1024 * 1024)
                                    .contentType("application/x-tar")
                                    .build());
                } catch (Exception error) {
                    throw new IllegalStateException("上传沙箱快照失败：" + error.getMessage(), error);
                }
            }

            @Override
            public InputStream download(String snapshotId) {
                return open(snapshotKey(snapshotId));
            }

            @Override
            public boolean exists(String snapshotId) {
                ensureBucket();
                try {
                    client.statObject(
                            StatObjectArgs.builder()
                                    .bucket(bucket())
                                    .object(snapshotKey(snapshotId))
                                    .build());
                    return true;
                } catch (Exception error) {
                    return false;
                }
            }
        };
    }

    /** 返回对象最后修改时间。 */
    public Instant lastModified(String objectKey) {
        return stat(objectKey).lastModified().toInstant();
    }

    /** 确保存储桶存在；未启用对象存储时抛错。 */
    private void ensureBucket() {
        if (!properties.isEnabled()) {
            throw new IllegalStateException("对象存储未启用");
        }
        if (bucketReady) return;
        synchronized (this) {
            if (bucketReady) return;
            try {
                boolean exists =
                        client.bucketExists(
                                BucketExistsArgs.builder().bucket(bucket()).build());
                if (!exists) {
                    client.makeBucket(
                            MakeBucketArgs.builder().bucket(bucket()).build());
                }
                bucketReady = true;
            } catch (Exception error) {
                throw new IllegalStateException(
                        "初始化 MinIO 存储桶失败：" + error.getMessage(), error);
            }
        }
    }

    /** 返回配置的存储桶名。 */
    private String bucket() {
        return properties.getBucket();
    }

    /** 生成快照对象键。 */
    private String snapshotKey(String snapshotId) {
        return "snapshots/" + safeSegment(snapshotId) + ".tar";
    }

    /** 计算文件 SHA-256。 */
    private String sha256(Path file) {
        try (InputStream input = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) >= 0) {
                if (read > 0) digest.update(buffer, 0, read);
            }
            StringBuilder result = new StringBuilder();
            for (byte value : digest.digest()) {
                result.append(String.format("%02x", value));
            }
            return result.toString();
        } catch (Exception error) {
            throw new IllegalStateException("计算产物哈希失败", error);
        }
    }

    /** 计算内存中产物的 SHA-256。 */
    private static String sha256(byte[] content) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(content);
            StringBuilder result = new StringBuilder();
            for (byte value : digest) {
                result.append(String.format("%02x", value));
            }
            return result.toString();
        } catch (Exception error) {
            throw new IllegalStateException("计算产物哈希失败", error);
        }
    }

    /** 把字节摘要转换为小写十六进制。 */
    private static String hex(byte[] digest) {
        StringBuilder result = new StringBuilder(digest.length * 2);
        for (byte value : digest) {
            result.append(String.format("%02x", value));
        }
        return result.toString();
    }

    /** 清洗路径片段，避免非法字符。 */
    private String safeSegment(String value) {
        String safe = value == null ? "unknown" : value.trim();
        safe = safe.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (safe.isBlank()) safe = "unknown";
        return safe.length() > 180 ? safe.substring(0, 180) : safe;
    }

    /** 拼接路径与异常摘要信息。 */
    private String safeMessage(String path, Exception error) {
        String message = error.getMessage();
        return path + (message == null || message.isBlank() ? "" : "：" + message);
    }
}
