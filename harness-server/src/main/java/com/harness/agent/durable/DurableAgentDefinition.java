package com.harness.agent.durable;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.harness.agent.spi.HarnessMode;
import com.harness.agent.spi.WorkspacePermission;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 冻结后的 Agent 定义；模型统一从运维配置实时读取，不再写入定义快照。 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DurableAgentDefinition(
        String ownerUsername,
        String workspaceDir,
        String kind,
        Long agentId,
        String name,
        String sysPrompt,
        HarnessMode mode,
        WorkspacePermission permission,
        boolean planMode,
        String goal,
        int maxIters,
        int compactionTrigger,
        int compactionKeep,
        int compactionReserved,
        List<String> skillNames,
        List<String> mcpNames,
        List<DurableMcpServer> mcpServers,
        List<DurableSubagentDefinition> subagents) {

    /** 紧凑构造：空列表统一为不可变空集合。 */
    public DurableAgentDefinition {
        skillNames = skillNames == null ? List.of() : List.copyOf(skillNames);
        mcpNames = mcpNames == null ? List.of() : List.copyOf(mcpNames);
        mcpServers = mcpServers == null ? List.of() : List.copyOf(mcpServers);
        subagents = subagents == null ? List.of() : List.copyOf(subagents);
    }

    /** 返回替换系统提示词后的新定义实例。 */
    public DurableAgentDefinition withSysPrompt(String value) {
        return new DurableAgentDefinition(
                ownerUsername,
                workspaceDir,
                kind,
                agentId,
                name,
                value,
                mode,
                permission,
                planMode,
                goal,
                maxIters,
                compactionTrigger,
                compactionKeep,
                compactionReserved,
                skillNames,
                mcpNames,
                mcpServers,
                subagents);
    }

    /** 子智能体定义；模型统一使用运维配置。 */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DurableSubagentDefinition(
            Long agentId,
            String name,
            String description,
            String sysPrompt,
            List<String> skillNames,
            List<String> mcpNames,
            List<DurableMcpServer> mcpServers) {

        public DurableSubagentDefinition {
            skillNames = skillNames == null ? List.of() : List.copyOf(skillNames);
            mcpNames = mcpNames == null ? List.of() : List.copyOf(mcpNames);
            mcpServers = mcpServers == null ? List.of() : List.copyOf(mcpServers);
        }
    }

    /** 冻结后的 MCP 连接声明。 */
    public record DurableMcpServer(
            String name,
            String transport,
            String command,
            List<String> args,
            String url,
            List<String> enableTools,
            Map<String, String> headers) {

        public DurableMcpServer {
            args = args == null ? List.of() : List.copyOf(args);
            enableTools = enableTools == null ? List.of() : List.copyOf(enableTools);
            headers = headers == null
                    ? Map.of()
                    : Collections.unmodifiableMap(new LinkedHashMap<>(headers));
        }
    }
}
