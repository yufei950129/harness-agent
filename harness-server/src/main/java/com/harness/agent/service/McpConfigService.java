package com.harness.agent.service;

import com.harness.agent.kernel.McpConfigProvider;
import io.agentscope.harness.agent.tools.McpServerConfig;
import io.agentscope.harness.agent.tools.ToolsConfig;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashSet;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import com.harness.agent.entity.McpServerEntity;
import com.harness.agent.mcp.McpConfigChangedEvent;
import com.harness.agent.mcp.McpHeaders;
import com.harness.agent.repository.McpServerRepo;

/** 管理 MCP 服务器配置，并将其暴露为声明式的 {@link ToolsConfig}。 */
@Service
public class McpConfigService implements McpConfigProvider {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(McpConfigService.class);

    /** MCP 服务器仓库。 */
    private final McpServerRepo servers;
    /** 配置变更事件发布器。 */
    private final ApplicationEventPublisher events;

	/** 通过构造器注入 MCP 服务器仓储。 */
    public McpConfigService(
            McpServerRepo servers, ApplicationEventPublisher events) {
        this.servers = servers;
        this.events = events;
    }

	/** 按 id 升序返回全部 MCP 服务器配置。 */
    public List<McpServerEntity> list() {
        return servers.findAllByOrderByIdAsc();
    }

	/**
	 * 新增一个 MCP 服务器配置。
	 *
	 * @param request 请求参数，包含名称、传输方式、命令、参数、地址及启用工具等字段
	 * @return 保存后的实体
	 * @throws IllegalArgumentException 名称或传输方式为空时抛出
	 */
    public McpServerEntity add(Map<String, Object> request) {
        McpServerEntity entity = new McpServerEntity();
        entity.setName(str(request.get("name")));
        entity.setTransport(normalizeTransport(request.get("transport"), request.get("type")));
        entity.setCommand(str(request.get("command")));
        entity.setArgs(str(request.get("args")));
        entity.setUrl(str(request.get("url")));
        entity.setHeaders(McpHeaders.normalize(request.get("headers")));
        entity.setEnableTools(str(request.get("enableTools")));
        entity.setEnabled(true);
        entity.setDefaultTool(Boolean.TRUE.equals(request.get("defaultTool")));
        entity.setCreatedAt(Instant.now());
        if (entity.getName() == null || entity.getName().isBlank()) {
            throw new IllegalArgumentException("名称不能为空");
        }
        if (entity.getTransport() == null || entity.getTransport().isBlank()) {
            throw new IllegalArgumentException("传输方式不能为空");
        }
        validateEndpoint(entity);
        McpServerEntity saved = servers.save(entity);
        publishChanged("新增 MCP 服务");
        return saved;
    }

	/**
	 * 修改 MCP 服务配置。名称作为已有智能体的引用标识保持不变。
	 *
	 * @param id 服务主键
	 * @param request 可修改字段
	 * @return 保存后的实体
	 */
    public McpServerEntity update(Long id, Map<String, Object> request) {
        McpServerEntity entity = require(id);
        String transport = normalizeTransport(request.get("transport"), request.get("type"));
        if (transport == null || transport.isBlank()) {
            throw new IllegalArgumentException("传输方式不能为空");
        }
        entity.setTransport(transport);
        entity.setCommand(str(request.get("command")));
        entity.setArgs(str(request.get("args")));
        entity.setUrl(str(request.get("url")));
        if (request.containsKey("headers")) {
            entity.setHeaders(McpHeaders.normalize(request.get("headers")));
        }
        entity.setEnableTools(str(request.get("enableTools")));
        if (request.containsKey("defaultTool")) {
            entity.setDefaultTool(Boolean.TRUE.equals(request.get("defaultTool")));
        }
        validateEndpoint(entity);
        McpServerEntity saved = servers.save(entity);
        publishChanged("修改 MCP 服务");
        return saved;
    }

	/** 按 id 删除 MCP 服务器配置。 */
    public void delete(Long id) {
        servers.deleteById(id);
        publishChanged("移除 MCP 服务");
    }

	/** 启用或停用 MCP 服务器；停用不会删除配置。 */
    public McpServerEntity setEnabled(Long id, boolean enabled) {
        McpServerEntity entity = require(id);
        entity.setEnabled(enabled);
        McpServerEntity saved = servers.save(entity);
        publishChanged(enabled ? "启用 MCP 服务" : "停用 MCP 服务");
        return saved;
    }

	/** 设置普通对话是否默认加载该 MCP 服务。 */
    public McpServerEntity setDefaultTool(Long id, boolean defaultTool) {
        McpServerEntity entity = require(id);
        entity.setDefaultTool(defaultTool);
        McpServerEntity saved = servers.save(entity);
        publishChanged(defaultTool ? "设为默认 MCP 工具" : "取消默认 MCP 工具");
        return saved;
    }

	/** 查询指定 MCP 服务，不存在时返回 404。 */
    public McpServerEntity require(Long id) {
        return servers
                .findById(id)
                .orElseThrow(
                        () ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND, "MCP 服务不存在"));
    }

	/** 构建包含全部可用 MCP 服务器的工具配置，没有可用项时返回 null。 */
    @Override
    public ToolsConfig toolsConfig() {
        List<McpServerEntity> all = servers.findAllByOrderByIdAsc();
        if (all.isEmpty()) {
            return null;
        }
        Map<String, McpServerConfig> map = new LinkedHashMap<>();
        for (McpServerEntity entity : all) {
            if (isActive(entity) && entity.isDefaultTool()) {
                map.put(entity.getName(), toConfig(entity));
            }
        }
        if (map.isEmpty()) {
            return null;
        }
        ToolsConfig toolsConfig = new ToolsConfig();
        toolsConfig.setMcpServers(map);
        return toolsConfig;
    }

	/**
	 * 仅按指定名称集合构建 MCP 工具配置。
	 *
	 * @param names 需要的 MCP 服务器名称集合
	 * @return 工具配置，没有匹配项时返回 null
	 */
    public ToolsConfig toolsConfigFor(List<String> names) {
        if (names == null || names.isEmpty()) {
            return null;
        }
        Set<String> wanted = new HashSet<>(names);
        Map<String, McpServerConfig> map = new LinkedHashMap<>();
        for (McpServerEntity entity : servers.findAllByOrderByIdAsc()) {
            if (wanted.contains(entity.getName()) && isActive(entity)) {
                map.put(entity.getName(), toConfig(entity));
            }
        }
        if (map.isEmpty()) {
            return null;
        }
        ToolsConfig toolsConfig = new ToolsConfig();
        toolsConfig.setMcpServers(map);
        return toolsConfig;
    }

	/** 把数据库实体转换为 AgentScope 的 {@link McpServerConfig}。 */
    private McpServerConfig toConfig(McpServerEntity entity) {
        McpServerConfig config = new McpServerConfig();
        config.setTransport(entity.getTransport());
        if (notBlank(entity.getCommand())) {
            config.setCommand(entity.getCommand().trim());
        }
        if (notBlank(entity.getArgs())) {
            config.setArgs(split(entity.getArgs()));
        }
        if (notBlank(entity.getUrl())) {
            config.setUrl(entity.getUrl().trim());
        }
        if (!entity.getHeaders().isEmpty()) {
            config.setHeaders(entity.getHeaders());
        }
        if (notBlank(entity.getEnableTools())) {
            config.setEnableTools(split(entity.getEnableTools()));
        }
        return config;
    }

    /**
     * 跳过诸如 {@code mcp.example.com} 之类的文档占位地址。
     *
     * <p>如果把这类占位地址注册为真实 MCP 服务器，会让每次智能体构建
     * 都卡在 MCP 客户端完整 30 秒的超时上。</p>
     */
    private boolean isUsable(McpServerEntity entity) {
        String url = entity.getUrl();
        if (url != null && url.toLowerCase().contains("example.com")) {
            log.warn("Skipping placeholder MCP server '{}' ({})", entity.getName(), url);
            return false;
        }
        return true;
    }

	/** 只有显式启用的服务才会注册到智能体。 */
    private boolean isActive(McpServerEntity entity) {
        return entity.isEnabled() && isUsable(entity);
    }

    /** 校验 stdio 命令或 HTTP 地址是否填写完整。 */
    private void validateEndpoint(McpServerEntity entity) {
        if ("stdio".equals(entity.getTransport())
                && (entity.getCommand() == null || entity.getCommand().isBlank())) {
            throw new IllegalArgumentException("stdio 传输需要填写启动命令");
        }
        if (!"stdio".equals(entity.getTransport())
                && (entity.getUrl() == null || entity.getUrl().isBlank())) {
            throw new IllegalArgumentException("HTTP / SSE 传输需要填写服务地址");
        }
        if ("stdio".equals(entity.getTransport()) && !entity.getHeaders().isEmpty()) {
            throw new IllegalArgumentException("stdio 传输不支持自定义 HTTP 请求头");
        }
    }

    /** 归一化传输方式，并兼容标准配置中的 type 与 streamable_http 写法。 */
    private String normalizeTransport(Object transportValue, Object typeValue) {
        String value = str(transportValue);
        if (value == null) {
            value = str(typeValue);
        }
        if (value == null) {
            return null;
        }
        value = value.toLowerCase(Locale.ROOT);
        if ("streamable_http".equals(value) || "streamable-http".equals(value)) {
            return "http";
        }
        if ("http".equals(value) || "sse".equals(value) || "stdio".equals(value)) {
            return value;
        }
        throw new IllegalArgumentException("传输方式仅支持 http、sse 或 stdio");
    }

    /** 发布 MCP 配置变更事件，触发智能体缓存刷新。 */
    private void publishChanged(String reason) {
        events.publishEvent(new McpConfigChangedEvent(reason));
    }

	/** 把逗号分隔的字符串拆分为去掉空白后的非空字符串列表。 */
    private List<String> split(String value) {
        List<String> result = new ArrayList<>();
        for (String part : value.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return result;
    }

	/** 判断字符串是否非空且包含非空白字符。 */
    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

	/** 把任意对象安全转换为去除首尾空白后的字符串，空串返回 null。 */
    private String str(Object value) {
        if (value == null) {
            return null;
        }
        String s = value.toString().trim();
        return s.isEmpty() ? null : s;
    }
}

