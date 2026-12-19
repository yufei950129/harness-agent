package com.harness.agent.repository;

import io.agentscope.core.skill.AgentSkill;
import io.agentscope.core.skill.repository.AgentSkillRepository;
import io.agentscope.core.skill.repository.AgentSkillRepositoryInfo;
import java.util.List;

/** 将 PostgreSQL 中的手动技能以只读方式暴露给 AgentScope。 */
public class PostgresManualSkillRepository implements AgentSkillRepository {

    /** 技能来源标识。 */
    private static final String SOURCE = "manual:postgres";

    /** 只读技能列表快照。 */
    private final List<AgentSkill> skills;

    /** 以技能列表构造只读仓库。 */
    public PostgresManualSkillRepository(List<AgentSkill> skills) {
        this.skills = List.copyOf(skills);
    }

    /** 按名称获取技能，不存在时返回 null。 */
    @Override
    public AgentSkill getSkill(String name) {
        return skills.stream()
                .filter(skill -> skill.getName().equals(name))
                .findFirst()
                .orElse(null);
    }

    /** 返回全部技能名称。 */
    @Override
    public List<String> getAllSkillNames() {
        return skills.stream().map(AgentSkill::getName).toList();
    }

    /** 返回全部技能。 */
    @Override
    public List<AgentSkill> getAllSkills() {
        return skills;
    }

    /** 只读仓库，不支持保存。 */
    @Override
    public boolean save(List<AgentSkill> skills, boolean force) {
        return false;
    }

    /** 只读仓库，不支持删除。 */
    @Override
    public boolean delete(String skillName) {
        return false;
    }

    /** 判断技能是否存在。 */
    @Override
    public boolean skillExists(String skillName) {
        return skills.stream().anyMatch(skill -> skill.getName().equals(skillName));
    }

    /** 返回仓库信息。 */
    @Override
    public AgentSkillRepositoryInfo getRepositoryInfo() {
        return new AgentSkillRepositoryInfo("postgresql", SOURCE, false);
    }

    /** 返回来源标识。 */
    @Override
    public String getSource() {
        return SOURCE;
    }

    /** 只读仓库，忽略可写设置。 */
    @Override
    public void setWriteable(boolean writeable) {}

    /** 始终返回 false：本仓库不可写。 */
    @Override
    public boolean isWriteable() {
        return false;
    }
}
