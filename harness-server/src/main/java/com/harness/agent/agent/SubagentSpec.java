package com.harness.agent.agent;

import java.util.List;

/**
 * 父智能体配置中的子智能体声明。
 *
 * <p>支持两种模式：{@code existing} 引用已保存的自定义智能体，
 * {@code custom} 直接内联定义系统提示、技能和 MCP；模型统一使用运维配置。</p>
 */
public record SubagentSpec(
        String mode,
        Long agentId,
        String name,
        String description,
        String sysPrompt,
        List<String> skillNames,
        List<String> mcpNames) {}
