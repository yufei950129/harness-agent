package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import com.harness.agent.agent.AgentOutputFormat;

/** 用户自定义智能体实体：技能 + MCP + 子智能体；模型统一由运维配置提供。 */
@Entity
@Table(name = "t_custom_agents")
public class CustomAgentEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 名称，全局唯一。 */
    @Column(nullable = false, unique = true, length = 128)
    private String name;

    /** 系统提示词。 */
    @Column(nullable = false, length = 4000)
    private String sysPrompt;

    /** 技能名称列表，逗号分隔。 */
    @Column(length = 1024)
    private String skillNames;

    /** MCP 服务名称列表，逗号分隔。 */
    @Column(length = 1024)
    private String mcpNames;

    /** 子智能体配置 JSON。 */
    @Column(length = 4000)
    private String subagents;

    /** 最终回答格式：MARKDOWN、CARD 或 HTML。 */
    @Column(nullable = false, length = 16, columnDefinition = "varchar(16) default 'MARKDOWN'")
    private String outputMode = AgentOutputFormat.MARKDOWN;

    /** 自定义 HTML 模板。 */
    @Column(columnDefinition = "text")
    private String outputTemplate;

    /** 是否作为子智能体专用，不在普通对话的智能体选择中展示。 */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean subagent;

    /** 创建时间。 */
    @Column(nullable = false)
    private Instant createdAt;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 返回名称。 */
    public String getName() {
        return name;
    }

    /** 设置名称。 */
    public void setName(String name) {
        this.name = name;
    }

    /** 返回系统提示词。 */
    public String getSysPrompt() {
        return sysPrompt;
    }

    /** 设置系统提示词。 */
    public void setSysPrompt(String sysPrompt) {
        this.sysPrompt = sysPrompt;
    }

    /** 返回技能名称列表。 */
    public String getSkillNames() {
        return skillNames;
    }

    /** 设置技能名称列表。 */
    public void setSkillNames(String skillNames) {
        this.skillNames = skillNames;
    }

    /** 返回 MCP 名称列表。 */
    public String getMcpNames() {
        return mcpNames;
    }

    /** 设置 MCP 名称列表。 */
    public void setMcpNames(String mcpNames) {
        this.mcpNames = mcpNames;
    }

    /** 返回子智能体 JSON。 */
    public String getSubagents() {
        return subagents;
    }

    /** 设置子智能体 JSON。 */
    public void setSubagents(String subagents) {
        this.subagents = subagents;
    }

    /** 返回最终回答格式。 */
    public String getOutputMode() {
        return outputMode;
    }

    /** 设置最终回答格式。 */
    public void setOutputMode(String outputMode) {
        this.outputMode = outputMode;
    }

    /** 返回自定义 HTML 模板。 */
    public String getOutputTemplate() {
        return outputTemplate;
    }

    /** 设置自定义 HTML 模板。 */
    public void setOutputTemplate(String outputTemplate) {
        this.outputTemplate = outputTemplate;
    }

    /** 返回是否子智能体专用。 */
    public boolean isSubagent() {
        return subagent;
    }

    /** 设置是否子智能体专用。 */
    public void setSubagent(boolean subagent) {
        this.subagent = subagent;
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

