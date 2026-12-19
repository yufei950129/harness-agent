package com.harness.agent.service;

import com.harness.agent.kernel.SandboxSpecProvider;
import com.harness.agent.sandbox.HostExportDockerFilesystemSpec;
import com.harness.agent.sandbox.SandboxExportListener;
import com.harness.agent.repository.ChatSessionRepository;
import com.harness.agent.spi.FileChange;
import com.harness.agent.spi.FileChangeStore;
import com.harness.agent.service.ArtifactStorageService;
import io.agentscope.harness.agent.IsolationScope;
import io.agentscope.harness.agent.filesystem.spec.SandboxFilesystemSpec;
import io.agentscope.harness.agent.sandbox.snapshot.NoopSnapshotSpec;
import io.agentscope.harness.agent.sandbox.snapshot.RemoteSnapshotSpec;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Service;
import com.harness.agent.config.SandboxProperties;

/** 根据 {@link SandboxProperties} 构建 Docker 沙箱配置。 */
@Service
public class SandboxConfigService implements SandboxSpecProvider {

    /** 沙箱配置属性。 */
    private final SandboxProperties properties;
    /** 文件变更记录存储。 */
    private final FileChangeStore changeStore;
    /** 产物对象存储服务。 */
    private final ArtifactStorageService artifactStorage;
    /** 会话仓库，用于导出变更归属会话。 */
    private final ChatSessionRepository chatSessions;
    /** 导出变更的序号，从较大值起步，排在工具产生的记录之后。 */
    private final AtomicLong exportSeq = new AtomicLong(1_000_000_000L);

    /** 注入沙箱配置与产物、会话相关依赖。 */
    public SandboxConfigService(
            SandboxProperties properties,
            FileChangeStore changeStore,
            ArtifactStorageService artifactStorage,
            ChatSessionRepository chatSessions) {
        this.properties = properties;
        this.changeStore = changeStore;
        this.artifactStorage = artifactStorage;
        this.chatSessions = chatSessions;
    }

    /** 返回新的沙箱配置；未启用 Docker 时返回 null。 */
    @Override
    public SandboxFilesystemSpec spec() {
        if (!"docker".equalsIgnoreCase(properties.getType())) {
            return null;
        }
        SandboxProperties.Docker docker = properties.getDocker();
        HostExportDockerFilesystemSpec spec =
                new HostExportDockerFilesystemSpec(exportListener());
        spec.image(docker.getImage());
        spec.workspaceRoot(docker.getWorkspaceRoot());
        spec.network(docker.getNetwork());
        spec.memorySizeBytes(toBytes(docker.getMemoryMb()));
        spec.cpuCount(docker.getCpuCount());
        spec.isolationScope(parseScope(docker.getIsolationScope()));
        spec.workspaceProjectionEnabled(docker.isWorkspaceProjectionEnabled());
        spec.workspaceProjectionRoots(
                List.of(
                        "AGENTS.md",
                        "skills",
                        "subagents",
                        "knowledge",
                        ".skills-cache",
                        ".uploads"));
        if (docker.getSnapshotDir() != null && !docker.getSnapshotDir().isBlank()) {
            spec.snapshotSpec(new RemoteSnapshotSpec(artifactStorage.snapshotClient()));
        } else {
            spec.snapshotSpec(new NoopSnapshotSpec());
        }
        return spec;
    }

    /** 导出回调：把沙箱里生成并导出到宿主机的交付物登记为文件变更，供聊天展示。 */
    private SandboxExportListener exportListener() {
        return (namespace, sessionId, exported, relativePath) -> {
            registerArtifact(
                    ownerNamespace(namespace, sessionId), sessionId, relativePath, exported);
        };
    }

    /** 补录一个已经位于会话工作区中的产物。 */
    public FileChange registerArtifact(
            String namespace, String sessionId, String relativePath, Path exported) {
        if (changeStore == null) return null;
        // 同一路径可以在后续轮次被重新生成。每次刷新都创建独立产物版本和新的 artifactId，
        // 既避免数据库按 artifactId 查询到多行，也保留旧版本记录的可追溯性。
        ArtifactStorageService.StoredObject stored =
                artifactStorage.storeArtifact(namespace, sessionId, relativePath, exported, null);
        FileChange change =
                new FileChange(
                        exportSeq.incrementAndGet(),
                        System.currentTimeMillis(),
                        relativePath,
                        "",
                        0,
                        0,
                        stored.artifactId(),
                        stored.objectKey(),
                        stored.size(),
                        stored.sha256());
        changeStore.append(namespace, sessionId, change);
        return change;
    }

    /**
     * Durable 使用的 namespace 是运行域（如 harness），聊天产物归属应按 sessionId
     * 映射回真实用户名，否则文件导出成功但聊天页查询不到。
     */
    private String ownerNamespace(String runtimeNamespace, String sessionId) {
        if (chatSessions == null || sessionId == null || sessionId.isBlank()) {
            return runtimeNamespace;
        }
        return chatSessions
                .findBySessionId(sessionId)
                .map(session -> session.getUsername())
                .filter(username -> username != null && !username.isBlank())
                .orElse(runtimeNamespace);
    }

    /** 返回沙箱状态摘要。 */
    public Map<String, Object> info() {
        Map<String, Object> info = new LinkedHashMap<>();
        boolean docker = "docker".equalsIgnoreCase(properties.getType());
        info.put("type", docker ? "docker" : "none");
        info.put("enabled", docker);
        if (docker) {
            SandboxProperties.Docker d = properties.getDocker();
            info.put("image", d.getImage());
            info.put("workspaceRoot", d.getWorkspaceRoot());
            info.put("network", d.getNetwork());
            info.put("memoryMb", d.getMemoryMb());
            info.put("cpuCount", d.getCpuCount());
            info.put("isolationScope", d.getIsolationScope());
            info.put("workspaceProjectionEnabled", d.isWorkspaceProjectionEnabled());
            info.put("snapshotDir", d.getSnapshotDir());
        }
        return info;
    }

    /** 将 MB 转换为字节。 */
    private Long toBytes(Long memoryMb) {
        return memoryMb == null ? null : memoryMb * 1024L * 1024L;
    }

    /** 解析隔离级别字符串。 */
    private IsolationScope parseScope(String value) {
        if (value == null || value.isBlank()) {
            return IsolationScope.USER;
        }
        try {
            return IsolationScope.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return IsolationScope.USER;
        }
    }
}

