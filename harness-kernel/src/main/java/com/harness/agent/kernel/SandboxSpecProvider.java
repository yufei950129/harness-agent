package com.harness.agent.kernel;

import io.agentscope.harness.agent.filesystem.spec.SandboxFilesystemSpec;

/**
 * 沙箱文件系统配置提供方。
 *
 * <p>由 {@link AgentFactory} 使用；未启用沙箱时返回 null。</p>
 */
public interface SandboxSpecProvider {

    /** 返回新的沙箱配置；返回 null 表示使用默认本地文件系统。 */
    SandboxFilesystemSpec spec();
}
