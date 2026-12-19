package com.harness.agent.repository;

import io.agentscope.core.skill.AgentSkill;
import io.agentscope.core.skill.repository.AgentSkillRepository;
import io.agentscope.core.skill.repository.AgentSkillRepositoryInfo;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import io.agentscope.core.skill.util.SkillFileSystemHelper;

/**
 * 暴露单个技能仓库：其 {@code SKILL.md} 位于目录根部的常见“技能包”布局
 * （{@code SKILL.md} + {@code references/} + {@code scripts/}），
 * 而 {@link io.agentscope.core.skill.repository.FileSystemSkillRepository} 不会扫描该布局。
 */
public class SingleSkillDirectoryRepository implements AgentSkillRepository {

	/** 解析得到的单个技能。 */
    private final AgentSkill skill;
	/** 技能来源标识。 */
    private final String source;

	/** 解析目录根部的 SKILL.md 并构造技能仓库。 */
    public SingleSkillDirectoryRepository(Path dir, String source) throws IOException {
        Path skillFile = dir.resolve("SKILL.md");
        if (!Files.isRegularFile(skillFile)) {
            throw new IllegalArgumentException("目录下没有 SKILL.md：" + dir);
        }
        this.source = source;
        this.skill = SkillFileSystemHelper.loadSkillFromDirectory(dir, source, true);
    }

	/** 按名称获取技能，不匹配时返回 null。 */
    @Override
    public AgentSkill getSkill(String name) {
        return skill.getName().equals(name) ? skill : null;
    }

	/** 返回全部技能名称（只有一个）。 */
    @Override
    public List<String> getAllSkillNames() {
        return List.of(skill.getName());
    }

	/** 返回全部技能。 */
    @Override
    public List<AgentSkill> getAllSkills() {
        return List.of(skill);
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
        return skill.getName().equals(skillName);
    }

	/** 返回仓库信息。 */
    @Override
    public AgentSkillRepositoryInfo getRepositoryInfo() {
        return new AgentSkillRepositoryInfo("filesystem", source, false);
    }

	/** 返回来源标识。 */
    @Override
    public String getSource() {
        return source;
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
