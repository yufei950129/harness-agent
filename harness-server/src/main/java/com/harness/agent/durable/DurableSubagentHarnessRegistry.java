package com.harness.agent.durable;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** 记录已把 AsyncSubagent/Job route 注册到 Durable Runtime 的定义版本。 */
@Component
@ConditionalOnProperty(prefix = "harness.durable", name = "enabled", havingValue = "true")
public class DurableSubagentHarnessRegistry {

    /** 已注册子智能体路由的定义版本集合。 */
    private final Set<String> versions = ConcurrentHashMap.newKeySet();

    /** 登记已注册路由的定义版本。 */
    public void register(String definitionVersion) {
        versions.add(definitionVersion);
    }

    /** 判断定义版本是否已登记。 */
    public boolean registered(String definitionVersion) {
        return versions.contains(definitionVersion);
    }

    /** 返回定义版本对应的 harness 名称。 */
    public String harnessName(String definitionVersion) {
        return registered(definitionVersion)
                ? "harness-agent-" + definitionVersion
                : "harness";
    }
}
