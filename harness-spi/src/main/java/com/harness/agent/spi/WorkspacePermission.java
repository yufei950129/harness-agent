package com.harness.agent.spi;

/**
 * 工作区权限级别。
 *
 * <p>对用户展示中文标签，并映射到 AgentScope 的 {@code PermissionMode}。</p>
 */
public enum WorkspacePermission {
    /** 完全访问，跳过权限询问。 */
    FULL("BYPASS", "完全访问"),
    /** 自动接受编辑类操作。 */
    ACCEPT_EDITS("ACCEPT_EDITS", "自动接受编辑"),
    READONLY("EXPLORE", "只读"),
    ASK("DEFAULT", "默认（询问）");

    /** AgentScope 权限模式字符串。 */
    private final String mode;
    /** 面向用户的中文标签。 */
    private final String label;

    /** 以模式与标签构造枚举常量。 */
    WorkspacePermission(String mode, String label) {
        this.mode = mode;
        this.label = label;
    }

    /** 返回 AgentScope 权限模式字符串。 */
    public String mode() {
        return mode;
    }

    /** 返回中文标签。 */
    public String label() {
        return label;
    }

    /** 根据模式字符串解析权限，无法识别时回退到 {@link #FULL}。 */
    public static WorkspacePermission fromMode(String mode) {
        if (mode == null || mode.isBlank()) {
            return FULL;
        }
        for (WorkspacePermission p : values()) {
            if (p.mode.equalsIgnoreCase(mode)) {
                return p;
            }
        }
        return FULL;
    }
}
