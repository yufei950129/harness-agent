package com.harness.agent.service;

/** 运维修改统一模型配置后发布，用于失效缓存和刷新调度任务。 */
public record GlobalModelConfigChangedEvent(String provider, String modelName) {}
