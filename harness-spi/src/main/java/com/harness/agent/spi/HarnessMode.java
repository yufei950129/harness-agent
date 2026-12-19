package com.harness.agent.spi;

/**
 * Harness 运行模式。
 *
 * <p>不同模式对应不同的插件组合，{@code fromId} 负责把配置字符串转换成枚举。</p>
 */
public enum HarnessMode {
    /** 标准模式：全量工具组合。 */
    STANDARD("standard", "标准模式：全量工具组合"),
    /** PTC 模式：程序化工具调用。 */
    PTC("ptc", "PTC 模式：程序化工具调用"),
    MINIMAL("minimal", "极简模式：仅 shell 与文件编辑"),
    CREATIVE("creative", "创造模式：运行时动态组合插件");

    /** 模式稳定标识。 */
    private final String id;
    /** 模式中文说明。 */
    private final String description;

    /** 以标识与说明构造枚举常量。 */
    HarnessMode(String id, String description) {
        this.id = id;
        this.description = description;
    }

    /** 返回模式的稳定标识，例如 {@code standard}。 */
    public String id() {
        return id;
    }

    /** 返回模式的中文说明。 */
    public String description() {
        return description;
    }

    /** 根据字符串解析模式；无法识别时回退到 {@link #STANDARD}。 */
    public static HarnessMode fromId(String id) {
        if (id == null || id.isBlank()) {
            return STANDARD;
        }
        for (HarnessMode mode : values()) {
            if (mode.id.equalsIgnoreCase(id.trim())) {
                return mode;
            }
        }
        return STANDARD;
    }
}
