package com.harness.agent.kernel;

import io.agentscope.core.skill.SkillFilter;
import io.agentscope.core.skill.repository.AgentSkillRepository;
import java.util.List;

/**
 * 技能配置提供方。
 *
 * <p>提供技能仓库列表和可见性过滤器。</p>
 */
public interface SkillConfigProvider {

    /** 返回所有可用的技能仓库。 */
    List<AgentSkillRepository> repositories();

    /** 返回技能过滤规则；没有禁用技能时可为 null。 */
    SkillFilter filter();

    /** 返回普通对话的过滤规则，默认沿用全局过滤。 */
    default SkillFilter defaultFilter() {
        return filter();
    }
}
