package com.harness.agent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.harness.agent.entity.UserEntity;
import com.harness.agent.repository.UserRepository;
import com.harness.agent.config.HarnessProperties;
import com.harness.agent.entity.ChatSessionEntity;
import com.harness.agent.service.SessionService;
import io.agentscope.durable.DurableJson;
import io.agentscope.durable.DurableException;
import io.agentscope.durable.DurableMessages;
import io.agentscope.durable.DurableRuntime;
import io.agentscope.durable.DurableSession;
import io.agentscope.durable.DurableThread;
import io.agentscope.durable.DurableTurn;
import io.agentscope.durable.DurableTypes.SessionKey;
import io.agentscope.durable.DurableTypes.SessionView;
import io.agentscope.durable.DurableTypes.ThreadBinding;
import io.agentscope.durable.DurableTypes.TurnView;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import com.harness.agent.durable.DurableSubagentHarnessRegistry;

/** 管理 Durable Session 的创建、定义冻结和 Turn 提交。 */
@Service
@ConditionalOnProperty(prefix = "harness.durable", name = "enabled", havingValue = "true")
public class DurableSessionService {

    /** Session 元数据中的定义版本键。 */
    public static final String METADATA_DEFINITION_VERSION = "definitionVersion";
    /** Session 元数据中的用户名键。 */
    public static final String METADATA_USERNAME = "username";
    /** Session 元数据中的工作区键。 */
    public static final String METADATA_WORKSPACE = "workspace";

    /** Durable 运行时入口。 */
    private final DurableRuntime runtime;
    /** 冻结定义服务。 */
    private final DurableDefinitionService definitions;
    /** 用户数据仓库。 */
    private final UserRepository users;
    /** 聊天会话服务。 */
    private final SessionService sessions;
    /** Harness 全局配置。 */
    private final HarnessProperties properties;
    /** 子智能体 harness 注册表。 */
    private final DurableSubagentHarnessRegistry subagentHarnesses;

    /** 注入运行时、定义与会话相关依赖。 */
    public DurableSessionService(
            DurableRuntime runtime,
            DurableDefinitionService definitions,
            UserRepository users,
            SessionService sessions,
            HarnessProperties properties,
            DurableSubagentHarnessRegistry subagentHarnesses) {
        this.runtime = runtime;
        this.definitions = definitions;
        this.users = users;
        this.sessions = sessions;
        this.properties = properties;
        this.subagentHarnesses = subagentHarnesses;
    }

    /** 获取已有 Session，或按当前配置创建冻结定义的新 Session。 */
    public DurableSession open(String username, ChatSessionEntity chat) {
        UserEntity user =
                users.findByUsername(username)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.UNAUTHORIZED, "用户不存在"));
        String expectedVersion = definitions.freeze(user, chat);
        SessionKey key = new SessionKey(properties.getDurable().getNamespace(), chat.getSessionId());
        try {
            DurableSession session = runtime.getSession(key);
            SessionView existing = session.view();
            definitions.definitionVersion(existing.metadata());
            String threadId =
                    chat.getDurableThreadId() == null || chat.getDurableThreadId().isBlank()
                            ? existing.primaryThreadId()
                            : chat.getDurableThreadId();
            DurableThread active = session.getThread(threadId);
            String activeVersion = active.view().definition().definitionVersion();
            String expectedHarness = subagentHarnesses.harnessName(expectedVersion);
            String activeHarness = active.view().definition().harness();
            if (!expectedVersion.equals(activeVersion)
                    || !expectedHarness.equals(activeHarness)) {
                ensureSwitchable(active);
                threadId = newAgentThreadId(chat.getAgentId());
                session.createThread(threadId, "harness:" + expectedVersion);
            }
            chat.setDurableThreadId(threadId);
            sessions.updateDurableThread(username, chat.getSessionId(), threadId);
            return session;
        } catch (DurableException notFound) {
            if (notFound.code() != DurableException.Code.NOT_FOUND) throw notFound;
        }
        try {
            return create(username, chat, expectedVersion);
        } catch (DurableException conflict) {
            if (conflict.code() != DurableException.Code.CONFLICT) throw conflict;
            DurableSession session = runtime.getSession(key);
            String threadId = session.view().primaryThreadId();
            chat.setDurableThreadId(threadId);
            sessions.updateDurableThread(username, chat.getSessionId(), threadId);
            return session;
        }
    }

    /** 冻结定义并返回版本；调用方负责创建一个新的 ChatSession。 */
    public String freezeDefinition(String username, ChatSessionEntity chat) {
        UserEntity user =
                users.findByUsername(username)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.UNAUTHORIZED, "用户不存在"));
        return definitions.freeze(user, chat);
    }

    /** 创建 Session；define 是该 Session 的冻结定义版本。 */
    public DurableSession create(
            String username,
            ChatSessionEntity chat,
            String definitionVersion) {
        SessionKey key = new SessionKey(properties.getDurable().getNamespace(), chat.getSessionId());
        runtime.createSession(
                key,
                "harness:" + definitionVersion,
                metadata(
                        definitionVersion,
                        username,
                        chat.getWorkspaceDir(),
                        chat.getAgentId()));
        DurableSession session = runtime.getSession(key);
        String threadId = session.view().primaryThreadId();
        chat.setDurableThreadId(threadId);
        sessions.updateDurableThread(username, chat.getSessionId(), threadId);
        return session;
    }

    /** 关闭 Durable Session；不删除历史记录，供聊天会话删除时释放运行态。 */
    public void close(String username, String sessionId) {
        SessionKey key = new SessionKey(properties.getDurable().getNamespace(), sessionId);
        try {
            runtime.getSession(key).close();
        } catch (DurableException notFound) {
            if (notFound.code() != DurableException.Code.NOT_FOUND) throw notFound;
        }
    }

    /** 提交文本和图片输入；相同 requestId 会返回同一个 Turn。 */
    public DurableTurn submit(
            DurableSession session,
            String threadId,
            String requestId,
            String message,
            List<String> images) {
        List<DurableMessages.Content> content = new ArrayList<>();
        content.add(new DurableMessages.Text(message == null ? "" : message));
        if (images != null) {
            for (String image : images) {
                if (image != null && !image.isBlank()) {
                    content.add(
                            new DurableMessages.Image(
                                    new DurableMessages.Base64(
                                            mimeType(image), base64Data(image))));
                }
            }
        }
        return session.getThread(
                        threadId == null || threadId.isBlank()
                                ? session.view().primaryThreadId()
                                : threadId)
                .submit(requestId, new DurableMessages.Input("1", content));
    }

    /** 校验 Thread 是否可切换智能体，存在活动 Turn 时拒绝。 */
    private static void ensureSwitchable(DurableThread thread) {
        boolean active =
                thread.listTurns(null, 1).items().stream()
                        .anyMatch(turn -> !turn.status().terminal());
        if (active) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "当前任务尚未结束，完成或取消后再切换智能体");
        }
    }

    /** 生成自定义智能体专属 Thread ID。 */
    private static String newAgentThreadId(Long agentId) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return "agent-" + (agentId == null ? "default" : agentId) + "-" + suffix;
    }

    /** 构造 Session 元数据 JSON。 */
    private JsonNode metadata(
            String definitionVersion, String username, String workspace, Long agentId) {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put(METADATA_DEFINITION_VERSION, definitionVersion);
        value.put(METADATA_USERNAME, username);
        value.put(METADATA_WORKSPACE, workspace);
        value.put("agentId", agentId);
        return DurableJson.value(value);
    }

    /** 从 data URL 中提取 MIME 类型。 */
    private static String mimeType(String data) {
        String value = data == null ? "" : data.strip();
        if (value.startsWith("data:")) {
            int semicolon = value.indexOf(';');
            int comma = value.indexOf(',');
            if (semicolon > 5 && comma > semicolon) return value.substring(5, semicolon);
        }
        return "image/png";
    }

    /** 从 data URL 中提取 Base64 数据。 */
    private static String base64Data(String data) {
        String value = data == null ? "" : data.strip();
        if (!value.startsWith("data:")) return value;
        int comma = value.indexOf(',');
        return comma >= 0 ? value.substring(comma + 1) : value;
    }
}

