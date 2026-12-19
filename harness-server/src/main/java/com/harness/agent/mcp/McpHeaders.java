package com.harness.agent.mcp;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** 校验并归一化 MCP 自定义 HTTP 请求头。 */
public final class McpHeaders {

    /** 单个服务允许配置的最大请求头数量。 */
    public static final int MAX_HEADERS = 50;
    /** 请求头名称的最大长度。 */
    public static final int MAX_NAME_LENGTH = 128;
    /** 单个请求头值的最大长度。 */
    public static final int MAX_VALUE_LENGTH = 4096;

    /** RFC 9110 定义的 HTTP field-name 字符。 */
    private static final Pattern NAME = Pattern.compile("[!#$%&'*+.^_`|~0-9A-Za-z-]+");
    /** Java HTTP 客户端可安全传输的可见 ASCII、空格和水平制表符。 */
    private static final Pattern VALUE = Pattern.compile("[\\x20-\\x7E\\t]*");

    private McpHeaders() {}

    /**
     * 把请求中的 headers 参数校验为不可变的有序映射。
     *
     * <p>错误信息只包含字段名或请求头名称，不回显请求头值。</p>
     */
    public static Map<String, String> normalize(Object raw) {
        if (raw == null) {
            return Map.of();
        }
        if (!(raw instanceof Map<?, ?> source)) {
            throw new IllegalArgumentException("headers 必须是键值对象");
        }
        if (source.size() > MAX_HEADERS) {
            throw new IllegalArgumentException("请求头不能超过 " + MAX_HEADERS + " 项");
        }

        Map<String, String> normalized = new LinkedHashMap<>();
        Map<String, String> seenNames = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            if (!(entry.getKey() instanceof String rawName)) {
                throw new IllegalArgumentException("请求头名称必须是字符串");
            }
            if (!(entry.getValue() instanceof String rawValue)) {
                throw new IllegalArgumentException("请求头「" + safeName(rawName) + "」的值必须是字符串");
            }

            String name = rawName.trim();
            String value = rawValue.trim();
            if (name.isEmpty()) {
                throw new IllegalArgumentException("请求头名称不能为空");
            }
            if (name.length() > MAX_NAME_LENGTH) {
                throw new IllegalArgumentException("请求头名称不能超过 " + MAX_NAME_LENGTH + " 个字符");
            }
            if (!NAME.matcher(name).matches()) {
                throw new IllegalArgumentException("请求头名称「" + safeName(name) + "」格式不正确");
            }
            if (value.isEmpty()) {
                throw new IllegalArgumentException("请求头「" + name + "」的值不能为空");
            }
            if (value.length() > MAX_VALUE_LENGTH) {
                throw new IllegalArgumentException("请求头「" + name + "」的值不能超过 " + MAX_VALUE_LENGTH + " 个字符");
            }
            if (!VALUE.matcher(value).matches()) {
                throw new IllegalArgumentException("请求头「" + name + "」的值只能包含可见 ASCII 字符、空格或制表符");
            }

            String lowerName = name.toLowerCase(Locale.ROOT);
            if (seenNames.containsKey(lowerName)) {
                throw new IllegalArgumentException("请求头「" + name + "」重复，名称不区分大小写");
            }
            seenNames.put(lowerName, name);
            normalized.put(name, value);
        }
        return Collections.unmodifiableMap(normalized);
    }

    /** 只用于错误提示的安全名称，避免把非法名称中的控制字符带进日志。 */
    private static String safeName(String name) {
        if (name == null) {
            return "";
        }
        String trimmed = name.trim();
        if (trimmed.length() > 40) {
            trimmed = trimmed.substring(0, 40) + "…";
        }
        return trimmed.replaceAll("[\\p{Cntrl}]", "?");
    }
}
