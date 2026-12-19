package com.harness.agent.sandbox;

import java.nio.file.Path;

/**
 * 沙箱交付物导出回调。
 *
 * <p>沙箱里的脚本直接生成的文件不会经过宿主机侧的工具流水线，
 * 因此需要在这里把导出到宿主机的文件登记为一次文件变更，
 * 聊天里的产物卡片和右侧预览才能看到它。</p>
 */
@FunctionalInterface
public interface SandboxExportListener {

    /**
     * 一个文件已导出到宿主机。
     *
     * @param namespace 用户名（变更日志命名空间）
     * @param sessionId 会话 ID
     * @param exported  导出后的宿主机绝对路径
     */
    void onExported(String namespace, String sessionId, Path exported, String relativePath);
}
