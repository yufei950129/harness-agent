package com.harness.agent.service;

import com.harness.agent.entity.UserEntity;
import com.harness.agent.repository.UserRepository;
import com.harness.agent.config.HarnessProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** 当前用户的系统提示词配置。 */
@Service
public class SystemPromptService {

    /** 系统提示词最大长度。 */
    private static final int MAX_PROMPT_LENGTH = 100_000;

    /** 用户数据仓库。 */
    private final UserRepository users;
    /** Harness 全局配置。 */
    private final HarnessProperties properties;
    /** Agent 缓存，提示词变化后需要清空。 */
    private final AgentCache agents;

    /** 注入用户、配置与 Agent 缓存依赖。 */
    public SystemPromptService(
            UserRepository users, HarnessProperties properties, AgentCache agents) {
        this.users = users;
        this.properties = properties;
        this.agents = agents;
    }

    /** 返回用户名对应的生效提示词。 */
    public String current(String username) {
        UserEntity user =
                users.findByUsername(username)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.UNAUTHORIZED, "用户不存在"));
        return current(user);
    }

    /** 返回用户实体的生效提示词，空值回退全局默认。 */
    public String current(UserEntity user) {
        String prompt = user.getSysPrompt();
        return prompt == null || prompt.isBlank() ? properties.getSysPrompt() : prompt;
    }

    /** 返回全局默认提示词。 */
    public String defaultValue() {
        return properties.getSysPrompt();
    }

    /** 更新用户系统提示词并清空 Agent 缓存。 */
    public String update(String username, String prompt) {
        String value = prompt == null ? "" : prompt.trim();
        if (value.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "系统提示词不能为空");
        }
        if (value.length() > MAX_PROMPT_LENGTH) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "系统提示词不能超过 100000 个字符");
        }
        UserEntity user =
                users.findByUsername(username)
                        .orElseThrow(
                                () ->
                                        new ResponseStatusException(
                                                HttpStatus.UNAUTHORIZED, "用户不存在"));
        user.setSysPrompt(value);
        users.save(user);
        agents.evictAll();
        return value;
    }
}
