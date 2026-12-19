package com.harness.agent.agent;

import java.util.Locale;

/** 把自定义智能体的最终回答格式约束追加到系统提示词。 */
public final class AgentOutputFormat {

    /** Markdown 普通回答模式。 */
    public static final String MARKDOWN = "MARKDOWN";
    /** 自动生成信息卡片模式。 */
    public static final String CARD = "CARD";
    /** 自定义 HTML 模板模式。 */
    public static final String HTML = "HTML";

    /** 工具类私有构造，禁止实例化。 */
    private AgentOutputFormat() {}

    /** 归一化输出模式，非法值回退 Markdown。 */
    public static String normalizeMode(String value) {
        if (value == null || value.isBlank()) {
            return MARKDOWN;
        }
        String mode = value.trim().toUpperCase(Locale.ROOT);
        return switch (mode) {
            case CARD, HTML -> mode;
            default -> MARKDOWN;
        };
    }

    /** 将输出格式约束追加到系统提示词。 */
    public static String apply(String sysPrompt, String modeValue, String template) {
        String prompt = sysPrompt == null ? "" : sysPrompt.trim();
        String mode = normalizeMode(modeValue);
        if (MARKDOWN.equals(mode)) {
            return prompt;
        }
        if (CARD.equals(mode)) {
            return prompt + "\n\n" + automaticCardInstruction();
        }
        if (template == null || template.isBlank()) {
            return prompt + "\n\n" + automaticCardInstruction();
        }
        return prompt + "\n\n" + customHtmlInstruction(template.trim());
    }

    /** 自动生成卡片的提示词片段。 */
    private static String automaticCardInstruction() {
        return """
                ## 最终回答格式
                完成所有分析和工具调用后，最终回答必须是一个可直接展示的信息卡片。
                只输出一个 ```html 代码块，代码块外不要添加解释、前言或 Markdown 标题。
                卡片要求：
                1. 使用完整 HTML 片段，不引用外部脚本、字体、图片或网络资源。
                2. 使用内联 CSS，宽度自适应，桌面端简洁、移动端可读。
                3. 根节点使用 class="agent-output-card"。
                4. 必须包含标题、结论摘要和正文区域；有结构化数据时使用清晰的分组、指标或列表。
                5. 颜色和布局应与内容语义一致，不要输出只有装饰作用的空卡片。
                """;
    }

    /** 自定义 HTML 模板的提示词片段。 */
    private static String customHtmlInstruction(String template) {
        return """
                ## 最终回答格式
                必须严格按照下面给出的 HTML 模板组织最终回答。
                只输出一个 ```html 代码块，代码块外不要添加解释、前言或 Markdown 标题。
                保留模板的结构和样式；把 {{title}}、{{summary}}、{{content}}、{{fields}}
                以及其他 {{...}} 占位符替换为本次任务的真实内容。没有对应内容的占位区域可以省略。
                不引用外部脚本、字体、图片或网络资源，不执行模板以外的重排。

                模板：
                ```html
                %s
                ```
                """
                .formatted(template);
    }
}
