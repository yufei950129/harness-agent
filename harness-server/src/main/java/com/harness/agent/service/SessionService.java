package com.harness.agent.service;

import com.harness.agent.config.HarnessProperties;
import com.harness.agent.spi.WorkspacePermission;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import com.harness.agent.entity.ChatSessionEntity;
import com.harness.agent.repository.ChatSessionRepository;

/** 创建和读取会话元数据。 */
@Service
public class SessionService {

    /** 会话仓库。 */
    private final ChatSessionRepository sessions;
    /** Harness 全局配置。 */
    private final HarnessProperties properties;
    /** 按会话 ID 分片加锁，避免同一新会话被并发补建时触发唯一键冲突。 */
    private final Object[] sessionLocks = createLocks();

    /** 注入会话仓库与全局配置。 */
    public SessionService(ChatSessionRepository sessions, HarnessProperties properties) {
        this.sessions = sessions;
        this.properties = properties;
    }

    /** 创建新会话并返回会话 ID。 */
    public String create(String username, String workspaceDir, String permission) {
        ChatSessionEntity session = new ChatSessionEntity();
        session.setSessionId(UUID.randomUUID().toString());
        session.setUsername(username);
        session.setWorkspaceDir(
                workspaceDir == null || workspaceDir.isBlank()
                        ? properties.getWorkspaceDir()
                        : workspaceDir);
        session.setPermission(WorkspacePermission.fromMode(permission).mode());
        session.setCreatedAt(Instant.now());
        sessions.save(session);
        return session.getSessionId();
    }

    /** 查询用户会话。 */
    public ChatSessionEntity get(String username, String sessionId) {
        if (username == null || username.isBlank() || sessionId == null || sessionId.isBlank()) {
            return null;
        }
        ChatSessionEntity owned = sessions.findBySessionIdAndUsername(sessionId, username).orElse(null);
        if (owned != null) return repairIfNeeded(owned);
        synchronized (lockFor(sessionId)) {
            owned = sessions.findBySessionIdAndUsername(sessionId, username).orElse(null);
            if (owned != null) return repairIfNeeded(owned);
            Optional<ChatSessionEntity> global = sessions.findBySessionId(sessionId);
            if (global.isPresent()) {
                ChatSessionEntity existing = global.get();
                if (!Objects.equals(username, existing.getUsername())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "会话标识已属于其他用户");
                }
                return repairIfNeeded(existing);
            }
            try {
                return createDefault(username, sessionId);
            } catch (DataIntegrityViolationException error) {
                ChatSessionEntity existing = sessions.findBySessionId(sessionId).orElseThrow(() -> error);
                if (!Objects.equals(username, existing.getUsername())) {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "会话标识已属于其他用户", error);
                }
                return repairIfNeeded(existing);
            }
        }
    }

    /** 只查询已存在且属于当前用户的会话，不自动补建。 */
    public Optional<ChatSessionEntity> findOwned(String username, String sessionId) {
        if (username == null || username.isBlank() || sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        return sessions.findBySessionIdAndUsername(sessionId, username)
                .map(this::repairIfNeeded);
    }

    /** 补齐历史记录里缺失的工作区/权限字段。 */
    private ChatSessionEntity repairIfNeeded(ChatSessionEntity session) {
        boolean dirty = false;
        if (session.getWorkspaceDir() == null || session.getWorkspaceDir().isBlank()) {
            session.setWorkspaceDir(properties.getWorkspaceDir());
            dirty = true;
        }
        if (session.getPermission() == null || session.getPermission().isBlank()) {
            session.setPermission(WorkspacePermission.FULL.mode());
            dirty = true;
        }
        return dirty ? sessions.save(session) : session;
    }

    /** 补建一条默认会话记录（历史数据缺失时自愈）。 */
    private ChatSessionEntity createDefault(String username, String sessionId) {
        ChatSessionEntity session = new ChatSessionEntity();
        session.setSessionId(sessionId);
        session.setUsername(username);
        session.setWorkspaceDir(properties.getWorkspaceDir());
        session.setPermission(WorkspacePermission.FULL.mode());
        session.setPlanMode(false);
        session.setCreatedAt(Instant.now());
        return sessions.save(session);
    }

    private static Object[] createLocks() {
        Object[] locks = new Object[64];
        for (int i = 0; i < locks.length; i++) locks[i] = new Object();
        return locks;
    }

    private Object lockFor(String sessionId) {
        return sessionLocks[(sessionId.hashCode() & Integer.MAX_VALUE) % sessionLocks.length];
    }

    /** 删除用户会话。 */
    public void delete(String username, String sessionId) {
        sessions.findBySessionIdAndUsername(sessionId, username).ifPresent(sessions::delete);
    }

    /** 更新会话权限。 */
    public void updatePermission(String username, String sessionId, String permission) {
        ChatSessionEntity session = get(username, sessionId);
        if (session == null) {
            return;
        }
        session.setPermission(WorkspacePermission.fromMode(permission).mode());
        sessions.save(session);
    }

    /** 更新计划模式开关。 */
    public void updatePlanMode(String username, String sessionId, boolean planMode) {
        ChatSessionEntity session = get(username, sessionId);
        if (session == null) {
            return;
        }
        session.setPlanMode(planMode);
        sessions.save(session);
    }

    /** 更新会话目标。 */
    public void updateGoal(String username, String sessionId, String goal) {
        ChatSessionEntity session = get(username, sessionId);
        if (session == null) {
            return;
        }
        session.setGoal(goal);
        sessions.save(session);
    }

    /** 更新绑定智能体。 */
    public void updateAgent(String username, String sessionId, Long agentId) {
        ChatSessionEntity session = get(username, sessionId);
        if (session == null) {
            return;
        }
        session.setAgentId(agentId);
        sessions.save(session);
    }

    /** 更新会话置顶状态。 */
    public void updatePinned(String username, String sessionId, boolean pinned) {
        ChatSessionEntity session = get(username, sessionId);
        if (session == null) {
            return;
        }
        session.setPinned(pinned);
        sessions.save(session);
    }

    /** 更新会话归档状态。 */
    public void updateArchived(String username, String sessionId, boolean archived) {
        ChatSessionEntity session = get(username, sessionId);
        if (session == null) {
            return;
        }
        session.setArchived(archived);
        sessions.save(session);
    }

    /** 更新会话显示标题。 */
    public void updateTitle(String username, String sessionId, String title) {
        ChatSessionEntity session = get(username, sessionId);
        if (session == null) {
            return;
        }
        String value = title == null ? "" : title.trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException("会话名称不能为空");
        }
        if (value.length() > 200) {
            throw new IllegalArgumentException("会话名称不能超过 200 个字符");
        }
        session.setTitle(value);
        sessions.save(session);
    }

    /** 移动会话到新工作区，并清除旧 Durable Thread 身份。 */
    public void updateWorkspace(String username, String sessionId, String workspaceDir) {
        ChatSessionEntity session = get(username, sessionId);
        if (session == null) {
            return;
        }
        session.setWorkspaceDir(workspaceDir);
        session.setDurableThreadId(null);
        session.setDurableTurnId(null);
        sessions.save(session);
    }

    /** 更新会话当前使用的 Durable Thread。 */
    public void updateDurableThread(String username, String sessionId, String threadId) {
        ChatSessionEntity session = get(username, sessionId);
        if (session == null) {
            return;
        }
        session.setDurableThreadId(threadId);
        sessions.save(session);
    }

    /** 保存最近一次 Durable Turn，供业务页面和排查页面定位真实执行。 */
    public void updateDurableTurn(
            String username, String sessionId, String threadId, String turnId) {
        ChatSessionEntity session = get(username, sessionId);
        if (session == null) return;
        session.setDurableThreadId(threadId);
        session.setDurableTurnId(turnId);
        sessions.save(session);
    }
}

