package com.harness.agent.sandbox;

import io.agentscope.harness.agent.sandbox.Sandbox;
import io.agentscope.harness.agent.sandbox.SandboxClient;
import io.agentscope.harness.agent.sandbox.SandboxState;
import io.agentscope.harness.agent.sandbox.WorkspaceSpec;
import io.agentscope.harness.agent.sandbox.impl.docker.DockerFilesystemSpec;
import io.agentscope.harness.agent.sandbox.impl.docker.DockerSandboxClient;
import io.agentscope.harness.agent.sandbox.impl.docker.DockerSandboxClientOptions;
import io.agentscope.harness.agent.sandbox.layout.WorkspaceEntry;
import io.agentscope.harness.agent.sandbox.layout.WorkspaceProjectionEntry;
import io.agentscope.harness.agent.sandbox.snapshot.SandboxSnapshotSpec;
import java.nio.file.Path;

/**
 * Docker 沙箱规格：把交付物文件导出回宿主工作区，其余行为与标准
 * {@link DockerFilesystemSpec} 一致。
 */
public class HostExportDockerFilesystemSpec extends DockerFilesystemSpec {

	/** 交付物导出回调（可为 null）。 */
    private final SandboxExportListener exportListener;

	/** 无回调构造（仅导出文件，不登记变更）。 */
    public HostExportDockerFilesystemSpec() {
        this(null);
    }

	/** 构造并注册导出回调。 */
    public HostExportDockerFilesystemSpec(SandboxExportListener exportListener) {
        this.exportListener = exportListener;
    }

	/** 创建客户端时替换为支持宿主导出的自定义客户端。 */
    @Override
    protected SandboxClient<?> createClient() {
        return new HostExportSandboxClient(exportListener);
    }

	/** 自定义客户端：包装标准 Docker 客户端，使其创建的沙箱具备宿主导出能力。 */
    private static final class HostExportSandboxClient
            implements SandboxClient<DockerSandboxClientOptions> {

		/** 被委托的标准 Docker 沙箱客户端。 */
        private final DockerSandboxClient delegate = new DockerSandboxClient();
		/** 交付物导出回调。 */
        private final SandboxExportListener exportListener;

		/** 构造客户端。 */
        private HostExportSandboxClient(SandboxExportListener exportListener) {
            this.exportListener = exportListener;
        }

		/** 创建沙箱并用 {@link HostExportSandbox} 包装，以便导出交付物。 */
        @Override
        public Sandbox create(
                WorkspaceSpec workspaceSpec,
                SandboxSnapshotSpec snapshotSpec,
                DockerSandboxClientOptions options) {
            return wrap(delegate.create(workspaceSpec, snapshotSpec, options), hostRoot(workspaceSpec));
        }

		/** 恢复沙箱状态并同样进行导出包装。 */
        @Override
        public Sandbox resume(SandboxState state) {
            return wrap(delegate.resume(state), hostRoot(state == null ? null : state.getWorkspaceSpec()));
        }

		/** 删除沙箱。 */
        @Override
        public void delete(Sandbox sandbox) {
            delegate.delete(sandbox);
        }

		/** 序列化沙箱状态。 */
        @Override
        public String serializeState(SandboxState state) {
            return delegate.serializeState(state);
        }

		/** 反序列化沙箱状态。 */
        @Override
        public SandboxState deserializeState(String json) {
            return delegate.deserializeState(json);
        }

		/** 反序列化沙箱状态，并附带快照规格。 */
        @Override
        public SandboxState deserializeState(String json, SandboxSnapshotSpec snapshotSpec) {
            return delegate.deserializeState(json, snapshotSpec);
        }

		/** 当宿主根目录存在时，用 {@link HostExportSandbox} 包装沙箱。 */
        private Sandbox wrap(Sandbox sandbox, Path hostRoot) {
            return hostRoot == null
                    ? sandbox
                    : new HostExportSandbox(sandbox, hostRoot, exportListener);
        }

		/** 从工作区规格中解析出宿主根目录路径。 */
        private Path hostRoot(WorkspaceSpec spec) {
            if (spec == null || spec.getEntries() == null) {
                return null;
            }
            for (WorkspaceEntry entry : spec.getEntries().values()) {
                if (entry instanceof WorkspaceProjectionEntry projection
                        && projection.getSourceRoot() != null
                        && !projection.getSourceRoot().isBlank()) {
                    return Path.of(projection.getSourceRoot());
                }
            }
            return null;
        }
    }
}
