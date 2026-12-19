package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** 用户配置的 MCP 服务器（声明式，最终映射到 {@code McpServerConfig}）。 */
@Entity
@Table(name = "t_mcp_servers")
public class McpServerEntity {

	/** 主键，自增。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

	/** MCP 服务器名称，不可重复。 */
    @Column(nullable = false, unique = true, length = 128)
    private String name;

	/** 传输方式，例如 stdio、sse 或 streamable-http。 */
    @Column(nullable = false, length = 32)
    private String transport;

	/** stdio 模式下需要启动的命令。 */
    @Column(length = 512)
    private String command;

	/** 启动命令的附加参数。 */
    @Column(length = 1024)
    private String args;

	/** 远程模式下 MCP 服务器的地址。 */
    @Column(length = 1024)
    private String url;

	/** 远程模式下随每次 MCP HTTP 请求发送的自定义请求头。 */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, String> headers = new LinkedHashMap<>();

	/** 允许启用的工具名称列表（逗号分隔）。 */
    @Column(length = 1024)
    private String enableTools;

	/** 是否允许该服务参与智能体工具注册。 */
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean enabled = true;

	/** 是否默认注入普通对话；关闭后仅供显式配置该服务的自定义智能体使用。 */
    @Column(nullable = false, columnDefinition = "boolean default true")
    private boolean defaultTool;

	/** 创建时间。 */
    @Column(nullable = false)
    private Instant createdAt;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回服务名称。 */
    public String getName() {
        return name;
    }

    /** 设置服务名称。 */
    public void setName(String name) {
        this.name = name;
    }

    /** 返回传输方式。 */
    public String getTransport() {
        return transport;
    }

    /** 设置传输方式。 */
    public void setTransport(String transport) {
        this.transport = transport;
    }

    /** 返回 stdio 启动命令。 */
    public String getCommand() {
        return command;
    }

    /** 设置 stdio 启动命令。 */
    public void setCommand(String command) {
        this.command = command;
    }

    /** 返回 stdio 命令参数。 */
    public String getArgs() {
        return args;
    }

    /** 设置 stdio 命令参数。 */
    public void setArgs(String args) {
        this.args = args;
    }

    /** 返回 HTTP / SSE 服务地址。 */
    public String getUrl() {
        return url;
    }

    /** 设置 HTTP / SSE 服务地址。 */
    public void setUrl(String url) {
        this.url = url;
    }

	/** 返回自定义请求头；没有配置时返回空映射。 */
    public Map<String, String> getHeaders() {
        return headers == null
                ? Map.of()
                : Collections.unmodifiableMap(headers);
    }

	/** 设置自定义请求头，复制映射以避免调用方后续修改实体状态。 */
    public void setHeaders(Map<String, String> headers) {
        this.headers = headers == null
                ? new LinkedHashMap<>()
                : new LinkedHashMap<>(headers);
    }

    /** 返回启用工具白名单。 */
    public String getEnableTools() {
        return enableTools;
    }

    /** 设置启用工具白名单。 */
    public void setEnableTools(String enableTools) {
        this.enableTools = enableTools;
    }

    /** 返回是否启用。 */
    public boolean isEnabled() {
        return enabled;
    }

    /** 设置是否启用。 */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** 返回是否默认注入普通对话。 */
    public boolean isDefaultTool() {
        return defaultTool;
    }

    /** 设置是否默认注入普通对话。 */
    public void setDefaultTool(boolean defaultTool) {
        this.defaultTool = defaultTool;
    }

    /** 返回创建时间。 */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** 设置创建时间。 */
    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
