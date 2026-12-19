package com.harness.agent.skill;

/** 技能集合变化事件，用于失效已经构建的 Agent 缓存。 */
public record SkillConfigChangedEvent(String reason) {}
