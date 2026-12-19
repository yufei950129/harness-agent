package com.harness.agent.repository;

import io.agentscope.core.skill.AgentSkill;
import io.agentscope.core.skill.repository.AgentSkillRepository;
import io.agentscope.core.skill.repository.AgentSkillRepositoryInfo;
import java.util.List;

/** 用同一把锁串行化对共享本地 Git 工作区的读取和同步。 */
public final class SynchronizedAgentSkillRepository implements AgentSkillRepository {

    private final AgentSkillRepository delegate;
    private final Object monitor;

    public SynchronizedAgentSkillRepository(AgentSkillRepository delegate, Object monitor) {
        this.delegate = delegate;
        this.monitor = monitor;
    }

    @Override
    public AgentSkill getSkill(String name) {
        synchronized (monitor) {
            return delegate.getSkill(name);
        }
    }

    @Override
    public List<String> getAllSkillNames() {
        synchronized (monitor) {
            return delegate.getAllSkillNames();
        }
    }

    @Override
    public List<AgentSkill> getAllSkills() {
        synchronized (monitor) {
            return delegate.getAllSkills();
        }
    }

    @Override
    public boolean save(List<AgentSkill> skills, boolean force) {
        synchronized (monitor) {
            return delegate.save(skills, force);
        }
    }

    @Override
    public boolean delete(String skillName) {
        synchronized (monitor) {
            return delegate.delete(skillName);
        }
    }

    @Override
    public boolean skillExists(String skillName) {
        synchronized (monitor) {
            return delegate.skillExists(skillName);
        }
    }

    @Override
    public AgentSkillRepositoryInfo getRepositoryInfo() {
        synchronized (monitor) {
            return delegate.getRepositoryInfo();
        }
    }

    @Override
    public String getSource() {
        synchronized (monitor) {
            return delegate.getSource();
        }
    }

    @Override
    public void setWriteable(boolean writeable) {
        synchronized (monitor) {
            delegate.setWriteable(writeable);
        }
    }

    @Override
    public boolean isWriteable() {
        synchronized (monitor) {
            return delegate.isWriteable();
        }
    }

    @Override
    public void close() {
        synchronized (monitor) {
            delegate.close();
        }
    }
}
