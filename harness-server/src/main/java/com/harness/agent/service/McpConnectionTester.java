package com.harness.agent.service;

import io.agentscope.core.tool.mcp.McpClientBuilder;
import io.agentscope.core.tool.mcp.McpClientWrapper;
import io.modelcontextprotocol.spec.McpSchema;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import com.harness.agent.entity.McpServerEntity;
import com.harness.agent.mcp.McpHeaders;

/** 临时建立 MCP 连接，用于保存前验证配置并发现工具。 */
@Service
public class McpConnectionTester {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(McpConnectionTester.class);
    /** 建立连接与初始化的超时时间。 */
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(15);
    /** 读取工具列表的超时时间。 */
    private static final Duration LIST_TIMEOUT = Duration.ofSeconds(15);
    /** 工具描述返回前端的最大长度。 */
    private static final int MAX_DESCRIPTION_LENGTH = 240;
    /** 用于脱敏地址中密钥参数的正则。 */
    private static final Pattern SECRET_QUERY =
            Pattern.compile(
                    "([?&](?:key|token|apikey|api_key|secret|access_token)=)[^&\\s]+",
                    Pattern.CASE_INSENSITIVE);
    /** 用于脱敏错误文本中 Bearer 凭证的正则。 */
    private static final Pattern SECRET_BEARER =
            Pattern.compile("(?i)(bearer\\s+)[A-Za-z0-9._~+/=-]+");

    /** 测试结果；连接失败也使用 200 返回，便于页面内联展示详细原因。 */
    public record TestResult(
            boolean ok,
            String serverName,
            int toolCount,
            List<ToolView> tools,
            String message,
            long latencyMs) {}

    /** 工具的精简展示数据，避免把完整入参 Schema 带回前端。 */
    public record ToolView(String name, String title, String description) {}

    /** 测试一个已保存的 MCP 服务。 */
    public TestResult test(McpServerEntity entity) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("name", entity.getName());
        request.put("transport", entity.getTransport());
        request.put("command", entity.getCommand());
        request.put("args", entity.getArgs());
        request.put("url", entity.getUrl());
        request.put("headers", entity.getHeaders());
        return test(request);
    }

    /** 按请求参数临时建立连接并读取工具列表。 */
    public TestResult test(Map<String, Object> request) {
        String name = str(request.get("name"));
        String transport = normalizeTransport(request.get("transport"), request.get("type"));
        String command = str(request.get("command"));
        String args = str(request.get("args"));
        String url = str(request.get("url"));
        String displayName = name == null || name.isBlank() ? "MCP 服务" : name;
        long startedAt = System.currentTimeMillis();

        if (transport == null) {
            return failed(displayName, startedAt, "请选择传输方式");
        }
        if ("stdio".equals(transport) && (command == null || command.isBlank())) {
            return failed(displayName, startedAt, "stdio 传输需要填写启动命令");
        }
        if (!"stdio".equals(transport) && (url == null || url.isBlank())) {
            return failed(displayName, startedAt, "HTTP / SSE 传输需要填写服务地址");
        }
        Map<String, String> headers;
        try {
            headers = McpHeaders.normalize(request.get("headers"));
        } catch (IllegalArgumentException invalidHeaders) {
            return failed(displayName, startedAt, invalidHeaders.getMessage());
        }
        if ("stdio".equals(transport) && !headers.isEmpty()) {
            return failed(displayName, startedAt, "stdio 传输不支持自定义 HTTP 请求头");
        }

        McpClientWrapper client = null;
        try {
            McpClientBuilder builder =
                    McpClientBuilder.create(displayName)
                            .timeout(CONNECT_TIMEOUT)
                            .initializationTimeout(CONNECT_TIMEOUT);
            if ("stdio".equals(transport)) {
                builder.stdioTransport(command.trim(), split(args).toArray(String[]::new));
            } else if ("sse".equals(transport)) {
                builder.sseTransport(url.trim());
            } else {
                builder.streamableHttpTransport(url.trim());
            }
            if (!headers.isEmpty()) {
                builder.headers(headers);
            }

            client = builder.buildSync();
            client.initialize().block(CONNECT_TIMEOUT);
            List<McpSchema.Tool> discovered =
                    client.listTools().block(LIST_TIMEOUT);
            List<ToolView> tools =
                    discovered == null
                            ? List.of()
                            : discovered.stream()
                                    .map(McpConnectionTester::toTool)
                                    .toList();
            String message =
                    tools.isEmpty()
                            ? "连接成功，但该服务没有注册任何工具"
                            : "连接成功，已读取 " + tools.size() + " 个工具";
            return new TestResult(
                    true,
                    displayName,
                    tools.size(),
                    tools,
                    message,
                    elapsed(startedAt));
        } catch (Exception error) {
            log.warn(
                    "MCP connection test failed for '{}': {}",
                    displayName,
                    safeMessage(error.getMessage(), headers.values()));
            return failed(
                    displayName,
                    startedAt,
                    "连接失败：" + readableError(error, headers.values()));
        } finally {
            if (client != null) {
                try {
                    client.close();
                } catch (Exception closeError) {
                    log.debug(
                            "Failed to close temporary MCP client '{}'",
                            displayName,
                            closeError);
                }
            }
        }
    }

    /** MCP 工具转精简展示对象。 */
    private static ToolView toTool(McpSchema.Tool tool) {
        return new ToolView(
                tool.name(),
                blankToNull(tool.title()),
                truncate(blankToNull(tool.description())));
    }

    /** 构造失败测试结果。 */
    private static TestResult failed(String name, long startedAt, String message) {
        return new TestResult(false, name, 0, List.of(), message, elapsed(startedAt));
    }

    /** 将底层异常翻译为用户可读的连接错误。 */
    private static String readableError(Exception error, Collection<String> secrets) {
        String value = safeMessage(error.getMessage(), secrets);
        if (value == null || value.isBlank()) {
            return "无法建立 MCP 会话";
        }
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.contains("timeout") || lower.contains("timed out")) {
            return "连接超时，请检查服务地址和网络";
        }
        if (lower.contains("401") || lower.contains("unauthorized")) {
            return "认证失败，请检查地址中的密钥或请求头中的访问凭证";
        }
        if (lower.contains("403") || lower.contains("forbidden")) {
            return "服务拒绝访问，请检查权限配置";
        }
        return value;
    }

    /** 脱敏查询参数、Bearer 凭证以及本次配置中的请求头值。 */
    private static String safeMessage(String value, Collection<String> secrets) {
        if (value == null) {
            return null;
        }
        String safe = SECRET_QUERY.matcher(value).replaceAll("$1••••");
        safe = SECRET_BEARER.matcher(safe).replaceAll("$1••••");
        for (String secret : secrets) {
            if (secret != null && !secret.isBlank()) {
                safe = safe.replace(secret, "••••");
            }
        }
        return safe.length() > 360 ? safe.substring(0, 360) + "…" : safe;
    }

    /** 归一化传输方式名称。 */
    private static String normalizeTransport(Object transportValue, Object typeValue) {
        String transport = str(transportValue);
        if (transport == null) {
            transport = str(typeValue);
        }
        if (transport == null) {
            return null;
        }
        String value = transport.trim().toLowerCase(Locale.ROOT);
        if ("streamable-http".equals(value) || "streamable_http".equals(value)) {
            return "http";
        }
        if (!"http".equals(value) && !"sse".equals(value) && !"stdio".equals(value)) {
            return null;
        }
        return value;
    }

    /** 逗号分隔字符串转非空列表。 */
    private static List<String> split(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (String part : csv.split(",")) {
            if (!part.isBlank()) {
                values.add(part.trim());
            }
        }
        return values;
    }

    /** 截断过长描述。 */
    private static String truncate(String value) {
        if (value == null || value.length() <= MAX_DESCRIPTION_LENGTH) {
            return value;
        }
        return value.substring(0, MAX_DESCRIPTION_LENGTH) + "…";
    }

    /** 空白字符串转 null。 */
    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** 任意对象转修剪后的字符串，空串返回 null。 */
    private static String str(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString().trim();
        return text.isEmpty() ? null : text;
    }

    /** 计算耗时毫秒，最小为 1。 */
    private static long elapsed(long startedAt) {
        return Math.max(1L, System.currentTimeMillis() - startedAt);
    }
}

