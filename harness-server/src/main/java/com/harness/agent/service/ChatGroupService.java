package com.harness.agent.service;

import com.harness.agent.config.HarnessProperties;
import com.harness.agent.entity.ChatGroupEntity;
import com.harness.agent.repository.ChatGroupRepository;
import com.harness.agent.repository.ChatSessionRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** 当前用户私有的对话分组服务。 */
@Service
public class ChatGroupService {

    /** 对话分组仓库。 */
    private final ChatGroupRepository groups;
    /** 会话仓库。 */
    private final ChatSessionRepository sessions;
    /** Harness 全局配置。 */
    private final HarnessProperties properties;

    /** 注入分组、会话与配置依赖。 */
    public ChatGroupService(
            ChatGroupRepository groups,
            ChatSessionRepository sessions,
            HarnessProperties properties) {
        this.groups = groups;
        this.sessions = sessions;
        this.properties = properties;
    }

    /** 分组视图。 */
    public record ChatGroupInfo(
            String groupId, String name, String workspaceDir, boolean pinned) {}

    /** 只返回当前用户创建的分组。 */
    public List<ChatGroupInfo> list(String username) {
        return groups.findByUsernameOrderByCreatedAtAsc(username).stream()
                .map(this::toInfo)
                .toList();
    }

    /** 在默认工作区下创建当前用户专属的分组目录。 */
    public ChatGroupInfo create(String username, String rawName) {
        String name = normalizeName(rawName);
        if (groups.existsByUsernameAndNameIgnoreCase(username, name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "分组名称已存在");
        }

        String groupId = UUID.randomUUID().toString();
        Path userRoot =
                Paths.get(properties.getWorkspaceDir())
                        .toAbsolutePath()
                        .normalize()
                        .resolve("users")
                        .resolve(userDirectory(username));
        Path groupDir = userRoot.resolve(groupId).normalize();
        if (!groupDir.startsWith(userRoot)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分组目录无效");
        }
        try {
            Files.createDirectories(groupDir);
        } catch (IOException error) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "创建分组目录失败", error);
        }

        ChatGroupEntity entity = new ChatGroupEntity();
        entity.setGroupId(groupId);
        entity.setUsername(username);
        entity.setName(name);
        entity.setWorkspaceDir(groupDir.toString());
        entity.setCreatedAt(Instant.now());
        return toInfo(groups.save(entity));
    }

    /** 修改当前用户自己的分组名称。 */
    public ChatGroupInfo update(String username, String groupId, String rawName) {
        String name = normalizeName(rawName);
        ChatGroupEntity entity =
                groups.findByGroupIdAndUsername(groupId, username)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "分组不存在"));
        if (groups.existsByUsernameAndNameIgnoreCaseAndGroupIdNot(
                username, name, groupId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "分组名称已存在");
        }
        entity.setName(name);
        return toInfo(groups.save(entity));
    }

    /** 置顶或取消置顶当前用户的分组。 */
    public ChatGroupInfo updatePinned(String username, String groupId, boolean pinned) {
        ChatGroupEntity entity =
                groups.findByGroupIdAndUsername(groupId, username)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "分组不存在"));
        entity.setPinned(pinned);
        return toInfo(groups.save(entity));
    }

    /** 归档或恢复分组内的全部会话。 */
    public void archiveChats(String username, String groupId, boolean archived) {
        ChatGroupEntity entity =
                groups.findByGroupIdAndUsername(groupId, username)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "分组不存在"));
        for (var session :
                sessions.findByUsernameAndWorkspaceDir(username, entity.getWorkspaceDir())) {
            session.setArchived(archived);
            sessions.save(session);
        }
    }

    /**
     * 移除分组。
     *
     * <p>分组中的会话迁回默认工作区，聊天历史保留；原工作目录不主动删除，避免误删产物。</p>
     */
    public void remove(String username, String groupId) {
        ChatGroupEntity entity =
                groups.findByGroupIdAndUsername(groupId, username)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "分组不存在"));
        for (var session :
                sessions.findByUsernameAndWorkspaceDir(username, entity.getWorkspaceDir())) {
            session.setWorkspaceDir(properties.getWorkspaceDir());
            session.setDurableThreadId(null);
            session.setDurableTurnId(null);
            sessions.save(session);
        }
        groups.delete(entity);
    }

    /**
     * 解析新建会话应使用的工作目录。
     *
     * <p>空分组使用系统默认工作区；自定义分组必须属于当前用户。</p>
     */
    public String resolveWorkspace(String username, String groupId) {
        if (groupId == null || groupId.isBlank()) {
            return properties.getWorkspaceDir();
        }
        ChatGroupEntity group =
                groups.findByGroupIdAndUsername(groupId, username)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.NOT_FOUND, "分组不存在"));
        Path workspace = Paths.get(group.getWorkspaceDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(workspace);
        } catch (IOException error) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "分组目录不可用", error);
        }
        return workspace.toString();
    }

    /** 将工作区路径解析成当前用户可读的名称。 */
    public String displayName(String username, String workspaceDir) {
        if (workspaceDir == null || workspaceDir.isBlank()) {
            return "默认工作区";
        }
        String normalized = normalizedPath(workspaceDir);
        for (ChatGroupEntity group : groups.findByUsernameOrderByCreatedAtAsc(username)) {
            if (normalized.equals(normalizedPath(group.getWorkspaceDir()))) {
                return group.getName();
            }
        }
        if (normalized.endsWith("/workspace")
                || normalized.endsWith("/.agentscope/workspace")
                || normalized.equals("workspace")) {
            return "默认工作区";
        }
        String fileName = Paths.get(workspaceDir).getFileName() == null
                ? workspaceDir
                : Paths.get(workspaceDir).getFileName().toString();
        return fileName.matches("(?i)[0-9a-f]{8}-[0-9a-f-]{20,}")
                ? "工作空间"
                : fileName;
    }

    /** 分组实体转视图对象。 */
    private ChatGroupInfo toInfo(ChatGroupEntity entity) {
        return new ChatGroupInfo(
                entity.getGroupId(),
                entity.getName(),
                entity.getWorkspaceDir(),
                entity.isPinned());
    }

    /** 归一化路径用于比较，失败时回退字符串清洗。 */
    private String normalizedPath(String path) {
        try {
            return Paths.get(path)
                    .toAbsolutePath()
                    .normalize()
                    .toString()
                    .replace('\\', '/')
                    .toLowerCase();
        } catch (Exception error) {
            return path.replace('\\', '/').replaceAll("/+$", "").toLowerCase();
        }
    }

    /** 校验并修剪分组名称。 */
    private String normalizeName(String rawName) {
        String name = rawName == null ? "" : rawName.trim();
        if (name.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分组名称不能为空");
        }
        if (name.length() > 40) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分组名称不能超过 40 个字符");
        }
        if (name.chars().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "分组名称包含无效字符");
        }
        return name;
    }

    /** 用户名目录使用可读片段 + 哈希，避免不同账号清洗后重名。 */
    private String userDirectory(String username) {
        String readable = username.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (readable.isBlank()) readable = "user";
        return readable + "-" + shortHash(username);
    }

    /** 计算用户名短哈希，用于目录去重。 */
    private String shortHash(String value) {
        try {
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < 4; i += 1) {
                result.append(String.format("%02x", digest[i]));
            }
            return result.toString();
        } catch (Exception error) {
            return Integer.toHexString(value.hashCode());
        }
    }
}
