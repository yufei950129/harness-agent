package com.harness.agent.service;

import com.harness.agent.entity.ChatAttachmentEntity;
import com.harness.agent.repository.ChatAttachmentRepository;
import com.harness.agent.entity.ChatSessionEntity;
import com.harness.agent.service.SessionService;
import com.harness.agent.service.ArtifactStorageService;
import io.minio.GetObjectResponse;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** 会话附件：MinIO 持久化，执行前按需物化到当前节点工作区。 */
@Service
public class AttachmentService {

    /** 附件记录仓库。 */
    private final ChatAttachmentRepository attachments;
    /** 会话服务。 */
    private final SessionService sessions;
    /** MinIO 对象存储服务。 */
    private final ArtifactStorageService storage;

    /** 注入附件、会话与存储依赖。 */
    public AttachmentService(
            ChatAttachmentRepository attachments,
            SessionService sessions,
            ArtifactStorageService storage) {
        this.attachments = attachments;
        this.sessions = sessions;
        this.storage = storage;
    }

    /** 上传结果视图对象。 */
    public record UploadedAttachment(
            String attachmentId,
            String name,
            String relativePath,
            String mimeType,
            long size,
            boolean image) {}

    /** 上传附件到 MinIO 并登记会话附件记录。 */
    public UploadedAttachment upload(String username, String sessionId, MultipartFile file) {
        ChatSessionEntity session = requireSession(username, sessionId);
        String originalName = safeFileName(file.getOriginalFilename());
        String attachmentId = UUID.randomUUID().toString();
        String storedName = attachmentId + "-" + originalName;
        String relativePath =
                ".uploads/" + safeSegment(sessionId) + "/" + storedName;
        String mimeType = resolveMimeType(file.getContentType(), originalName);
        Path temp = null;
        try {
            temp = Files.createTempFile("harness-upload-", ".tmp");
            file.transferTo(temp);
            ArtifactStorageService.StoredObject stored =
                    storage.storeAttachment(
                            username, sessionId, originalName, temp, attachmentId, mimeType);
            ChatAttachmentEntity entity = new ChatAttachmentEntity();
            entity.setAttachmentId(attachmentId);
            entity.setUsername(username);
            entity.setSessionId(sessionId);
            entity.setOriginalName(originalName);
            entity.setRelativePath(relativePath);
            entity.setObjectKey(stored.objectKey());
            entity.setMimeType(mimeType);
            entity.setSizeBytes(stored.size());
            entity.setSha256(stored.sha256());
            entity.setCreatedAt(Instant.now());
            attachments.save(entity);
            return new UploadedAttachment(
                    attachmentId,
                    originalName,
                    relativePath,
                    mimeType,
                    stored.size(),
                    mimeType.toLowerCase(Locale.ROOT).startsWith("image/"));
        } catch (Exception error) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "附件上传失败", error);
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (Exception ignored) {
                    // 临时文件清理失败不影响上传结果。
                }
            }
        }
    }

    /** 在 Agent 执行节点把 MinIO 附件拉取到会话工作区。 */
    public void materialize(String username, String sessionId, List<String> attachmentIds) {
        if (attachmentIds == null || attachmentIds.isEmpty()) return;
        ChatSessionEntity session = requireSession(username, sessionId);
        Path workspace = Path.of(session.getWorkspaceDir()).toAbsolutePath().normalize();
        for (String attachmentId : attachmentIds) {
            ChatAttachmentEntity entity =
                    attachments
                            .findByAttachmentIdAndUsernameAndSessionId(
                                    attachmentId, username, sessionId)
                            .orElseThrow(
                                    () ->
                                            new ResponseStatusException(
                                                    HttpStatus.NOT_FOUND, "附件不存在"));
            Path target = workspace.resolve(entity.getRelativePath()).normalize();
            if (!target.startsWith(workspace)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "附件路径不合法");
            }
            if (Files.isRegularFile(target)) continue;
            try {
                Files.createDirectories(target.getParent());
                Path temp = Files.createTempFile(target.getParent(), ".attachment-", ".tmp");
                try (GetObjectResponse object = storage.open(entity.getObjectKey())) {
                    Files.copy(object, temp, StandardCopyOption.REPLACE_EXISTING);
                }
                Files.move(
                        temp,
                        target,
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (Exception error) {
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR, "附件准备失败", error);
            }
        }
    }

    /** 返回会话附件记录列表。 */
    public List<ChatAttachmentEntity> list(String username, String sessionId) {
        return attachments.findByUsernameAndSessionId(username, sessionId);
    }

    /** 校验并返回当前用户拥有的会话。 */
    private ChatSessionEntity requireSession(String username, String sessionId) {
        return sessions
                .findOwned(username, sessionId)
                .orElseThrow(
                        () ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "会话不存在"));
    }

    /** 推断 MIME 类型，无法识别时回退二进制流。 */
    private static String resolveMimeType(String supplied, String fileName) {
        if (supplied != null
                && !supplied.isBlank()
                && !"application/octet-stream".equalsIgnoreCase(supplied)) {
            return supplied;
        }
        String guessed = URLConnection.guessContentTypeFromName(fileName);
        return guessed == null ? "application/octet-stream" : guessed;
    }

    /** 清洗上传文件名，去除路径与非法字符。 */
    private static String safeFileName(String original) {
        String raw = original == null ? "" : original.replace('\\', '/');
        int separator = raw.lastIndexOf('/');
        String value = separator >= 0 ? raw.substring(separator + 1) : raw;
        value = value.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        if (value.isBlank() || ".".equals(value) || "..".equals(value)) value = "attachment";
        return value.length() > 180 ? value.substring(0, 180) : value;
    }

    /** 清洗目录片段，避免路径穿越。 */
    private static String safeSegment(String value) {
        String safe = value == null ? "session" : value.replaceAll("[^a-zA-Z0-9._-]", "_");
        return safe.isBlank() || ".".equals(safe) || "..".equals(safe) ? "session" : safe;
    }
}
