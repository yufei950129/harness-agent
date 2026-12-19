package com.harness.agent.sandbox;

import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.harness.agent.sandbox.ExecResult;
import io.agentscope.harness.agent.sandbox.Sandbox;
import io.agentscope.harness.agent.sandbox.SandboxState;
import io.agentscope.harness.agent.sandbox.impl.docker.DockerSandboxState;
import io.agentscope.harness.agent.sandbox.snapshot.SandboxSnapshot;
import java.io.BufferedInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.commons.compress.archivers.tar.TarArchiveEntry;
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 沙箱装饰器：调用结束后把交付物文件导出回宿主工作区。
 *
 * <p>只导出文档/媒体类产物，源码文件、缓存和版本控制元数据仍留在沙箱内。</p>
 */
public class HostExportSandbox implements Sandbox {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(HostExportSandbox.class);
	/** 允许导出到宿主工作区的文件扩展名集合。 */
    private static final Set<String> EXPORT_EXTENSIONS =
            Set.of(
                    "pptx",
                    "ppt",
                    "docx",
                    "doc",
                    "xlsx",
                    "xls",
                    "pdf",
                    "png",
                    "jpg",
                    "jpeg",
                    "gif",
                    "svg",
                    "mp4",
                    "mp3",
                    "zip",
                    "html",
                    "csv",
                    "txt",
                    "md");

	/** 被装饰的底层沙箱。 */
    private final Sandbox delegate;
	/** 宿主工作区根目录。 */
    private final Path hostWorkspaceRoot;
	/** 沙箱内的工作区根路径。 */
    private final String sandboxWorkspaceRoot;
	/** 确保导出只执行一次的原子标志。 */
    private final AtomicBoolean exported = new AtomicBoolean(false);
	/** 导出回调：把导出结果登记为文件变更。 */
    private final SandboxExportListener exportListener;
	/** 最近一次执行时的用户名，用作变更日志命名空间。 */
    private volatile String namespace;
	/** 最近一次执行时的会话 ID，用作变更日志的会话键。 */
    private volatile String sessionId;
	/** 构造装饰器，并记录宿主与沙箱的工作区根路径。 */
    public HostExportSandbox(Sandbox delegate, Path hostWorkspaceRoot) {
        this(delegate, hostWorkspaceRoot, null);
    }

	/** 构造装饰器，并注册导出回调。 */
    public HostExportSandbox(
            Sandbox delegate, Path hostWorkspaceRoot, SandboxExportListener exportListener) {
        this.delegate = delegate;
        this.exportListener = exportListener;
        this.hostWorkspaceRoot =
                hostWorkspaceRoot == null ? null : hostWorkspaceRoot.toAbsolutePath().normalize();
        SandboxState state = delegate.getState();
        this.sandboxWorkspaceRoot =
                state != null && state.getWorkspaceSpec() != null
                        ? state.getWorkspaceSpec().getRoot()
                        : null;
    }

	/** 启动沙箱。 */
    @Override
    public void start() throws Exception {
        // 每次启动都是一次新的执行周期，允许本轮结束时重新导出。
        this.exported.set(false);
        reconcileDockerContainerState();
        delegate.start();
    }

    /**
     * 纠正过期的 Docker 容器状态。
     *
     * <p>DockerSandbox 只按状态中的 containerId 判断容器是否存在；如果上一轮在创建容器后、
     * 持久化新 ID 前被中断，状态会保留旧 ID，而 Docker 中已存在同名新容器。此时直接调用
     * {@code docker run --name} 会报名字冲突。这里先按确定性的容器名找回真实 ID，再交给
     * 底层沙箱复用或重启。</p>
     */
    private void reconcileDockerContainerState() {
        SandboxState state = delegate.getState();
        if (!(state instanceof DockerSandboxState dockerState)) {
            return;
        }
        String containerName = dockerState.getContainerName();
        if (containerName == null || containerName.isBlank()) {
            String sessionId = dockerState.getSessionId();
            if (sessionId == null || sessionId.isBlank()) {
                return;
            }
            containerName = "agentscope-sandbox-" + sessionId;
        }
        String actualId = inspectContainerId(containerName);
        if (actualId == null || actualId.isBlank()) {
            return;
        }
        String persistedId = dockerState.getContainerId();
        if (actualId.equals(persistedId)) {
            return;
        }
        log.warn(
                "[sandbox-docker] Reconcile stale container state: name={}, persistedId={}, actualId={}",
                containerName,
                persistedId,
                actualId);
        dockerState.setContainerName(containerName);
        dockerState.setContainerId(actualId);
    }

    /** 查询指定名称的 Docker 容器 ID；不存在或查询超时返回 null。 */
    private static String inspectContainerId(String containerName) {
        try {
            Process process =
                    new ProcessBuilder(
                                    "docker",
                                    "inspect",
                                    "--format",
                                    "{{.Id}}",
                                    containerName)
                            .redirectErrorStream(true)
                            .start();
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return null;
            }
            if (process.exitValue() != 0) {
                return null;
            }
            String output =
                    new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8)
                            .trim();
            return output.isBlank() ? null : output;
        } catch (Exception e) {
            log.warn(
                    "[sandbox-docker] Failed to inspect container by name {}: {}",
                    containerName,
                    e.getMessage());
            return null;
        }
    }

	/** 停止沙箱并执行一次导出。 */
    @Override
    public void stop() throws Exception {
        // 必须先 stop：AbstractBaseSandbox.stop() 会把容器内最新工作区写入快照。
        // 如果先导出，读到的是上一轮旧快照，本轮新生成的文件会全部漏掉。
        boolean persisted = false;
        try {
            delegate.stop();
            persisted = true;
        } finally {
            exportOnce(persisted);
        }
    }

	/** 彻底关闭沙箱。 */
    @Override
    public void shutdown() throws Exception {
        delegate.shutdown();
    }

	/** 关闭时先停止（含导出），再关闭底层沙箱。 */
    @Override
    public void close() throws Exception {
        try {
            stop();
        } catch (Exception e) {
            log.warn("[sandbox-export] stop failed during close: {}", e.getMessage(), e);
        }
        shutdown();
    }

	/** 判断沙箱是否正在运行。 */
    @Override
    public boolean isRunning() {
        return delegate.isRunning();
    }

	/** 获取沙箱当前状态。 */
    @Override
    public SandboxState getState() {
        return delegate.getState();
    }

	/** 在沙箱中执行命令。 */
    @Override
    public ExecResult exec(RuntimeContext runtimeContext, String command, Integer timeoutSeconds)
            throws Exception {
        if (runtimeContext != null && runtimeContext.getUserId() != null) {
            this.namespace = runtimeContext.getUserId();
        }
        if (runtimeContext != null && runtimeContext.getSessionId() != null) {
            this.sessionId = runtimeContext.getSessionId();
        }
        return delegate.exec(runtimeContext, command, timeoutSeconds);
    }

	/** 持久化沙箱工作区为归档流。 */
    @Override
    public InputStream persistWorkspace() throws Exception {
        return delegate.persistWorkspace();
    }

	/** 用归档流还原沙箱工作区。 */
    @Override
    public void hydrateWorkspace(InputStream archive) throws Exception {
        delegate.hydrateWorkspace(archive);
    }

	/** 保证每个执行周期只导出一次：无宿主根目录或已导出则直接返回。 */
    private void exportOnce(boolean stopped) {
        if (hostWorkspaceRoot == null || !exported.compareAndSet(false, true)) {
            return;
        }
        try (InputStream archive = archiveStream(stopped)) {
            if (archive == null) {
                return;
            }
            exportArchive(archive);
        } catch (Exception e) {
            log.warn("[sandbox-export] failed to export workspace: {}", e.getMessage(), e);
        }
    }

	/**
     * 获取本轮最新的工作区归档。
     *
     * <p>正常情况下 {@code stop()} 已把最新内容写入快照，直接读取快照即可；
     * 如果持久化失败，容器通常仍在运行，回退到实时工作区归档。</p>
     */
    private InputStream archiveStream(boolean stopped) throws Exception {
        SandboxState state = delegate.getState();
        SandboxSnapshot snapshot = state != null ? state.getSnapshot() : null;
        if (stopped && snapshot != null && snapshot.isRestorable()) {
            return snapshot.restore();
        }
        return delegate.persistWorkspace();
    }

	/** 遍历 tar 归档，把可导出的文件安全写入宿主工作区。 */
    private void exportArchive(InputStream archive) throws Exception {
        try (TarArchiveInputStream tar = new TarArchiveInputStream(new BufferedInputStream(archive))) {
            TarArchiveEntry entry;
            while ((entry = tar.getNextEntry()) != null) {
                if (!entry.isFile()) {
                    continue;
                }
                String name = normalizeEntryName(entry.getName());
                if (name == null || isIgnoredExportPath(name) || !isExportable(name)) {
                    continue;
                }
                Path target = hostWorkspaceRoot.resolve(name).normalize();
                if (!target.startsWith(hostWorkspaceRoot)) {
                    continue;
                }
                Path parent = target.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                // 用归档内文件时间与宿主副本比较，判断本轮是否真的新增/修改过。
                // 只比较宿主文件时间会把“本轮覆盖了旧文件”误判为未变化。
                long entryModified = entry.getLastModifiedDate().getTime();
                boolean changed =
                        !Files.exists(target)
                                || (entryModified > 0
                                        && entryModified
                                                > Files.getLastModifiedTime(target).toMillis());
                if (!changed) {
                    continue;
                }
                Files.copy(tar, target, StandardCopyOption.REPLACE_EXISTING);
                recordExport(target, name);
            }
        }
    }

	/** 把导出到宿主机的交付物登记为一次文件变更。 */
    private void recordExport(Path target, String relativePath) {
        if (exportListener == null) {
            return;
        }
        String user = namespace;
        String session = this.sessionId;
        if (session == null || session.isBlank()) {
            SandboxState state = delegate.getState();
            session = state == null ? null : state.getSessionId();
        }
        if (user == null || user.isBlank() || session == null || session.isBlank()) {
            log.info(
                    "[sandbox-export] skip recording {} (namespace={}, session={})",
                    target.getFileName(),
                    user,
                    session);
            return;
        }
        try {
            exportListener.onExported(
                    user, session, target.toAbsolutePath().normalize(), relativePath);
            log.info("[sandbox-export] recorded artifact {}", target);
        } catch (Exception e) {
            log.warn("[sandbox-export] failed to record exported file {}: {}", target, e.getMessage());
        }
    }

	/** 规整 tar 条目名：统一分隔符、去掉前缀并剥离沙箱工作区根路径。 */
    private String normalizeEntryName(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String name = raw.replace('\\', '/').trim();
        while (name.startsWith("./")) {
            name = name.substring(2);
        }
        if (name.startsWith("/")) {
            name = name.substring(1);
        }
        if (sandboxWorkspaceRoot != null && !sandboxWorkspaceRoot.isBlank()) {
            String root = sandboxWorkspaceRoot.replace('\\', '/');
            while (root.startsWith("/")) {
                root = root.substring(1);
            }
            if (!root.isBlank() && name.startsWith(root + "/")) {
                name = name.substring(root.length() + 1);
            }
        }
        if (name.isBlank() || name.contains("..")) {
            return null;
        }
        return name;
    }

	/** 判断文件扩展名是否在可导出集合内。 */
    private boolean isExportable(String name) {
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return false;
        }
        return EXPORT_EXTENSIONS.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

	/** 判断路径是否属于应忽略的内部目录（技能、缓存、版本控制等）。 */
    private boolean isIgnoredExportPath(String name) {
        String normalized = name.toLowerCase(Locale.ROOT);
        return normalized.equals("agents.md")
                || normalized.startsWith("skills/")
                || normalized.startsWith("subagents/")
                || normalized.startsWith("knowledge/")
                || normalized.startsWith("memory/")
                || normalized.startsWith("agents/")
                || normalized.startsWith("sessions/")
                || normalized.startsWith("default/")
                || normalized.startsWith(".skills-cache/")
                || normalized.startsWith(".agentscope/")
                || normalized.startsWith(".uploads/")
                || normalized.startsWith(".git/")
                || normalized.startsWith("node_modules/")
                || normalized.contains("/node_modules/");
    }
}
