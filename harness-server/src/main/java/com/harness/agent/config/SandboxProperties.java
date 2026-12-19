package com.harness.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code harness.sandbox.*} 沙箱配置。 */
@ConfigurationProperties(prefix = "harness.sandbox")
public class SandboxProperties {

    /** 沙箱类型：none / docker。 */
    private String type = "none";

    /** Docker 沙箱子配置。 */
    private final Docker docker = new Docker();

    /** 返回沙箱类型。 */
    public String getType() {
        return type;
    }

    /** 设置沙箱类型。 */
    public void setType(String type) {
        this.type = type;
    }

    /** 返回 Docker 配置。 */
    public Docker getDocker() {
        return docker;
    }

    /** Docker 沙箱子配置。 */
    public static class Docker {

        /** 镜像名称。 */
        private String image = "python:3.12-slim";
        /** 容器内工作区根目录。 */
        private String workspaceRoot = "/workspace";
        /** 网络模式。 */
        private String network = "bridge";
        /** 内存限制（MB）。 */
        private Long memoryMb = 2048L;
        /** CPU 核数。 */
        private Long cpuCount = 2L;
        /** 隔离级别。 */
        private String isolationScope = "USER";
        /** 是否投影宿主工作区。 */
        private boolean workspaceProjectionEnabled = true;
        /** 快照开关：非空时使用 MinIO 远程快照。 */
        private String snapshotDir = ".agentscope/sandbox-snapshots";

        /** 返回镜像名称。 */
        public String getImage() {
            return image;
        }

        /** 设置镜像名称。 */
        public void setImage(String image) {
            this.image = image;
        }

        /** 返回容器内工作区根目录。 */
        public String getWorkspaceRoot() {
            return workspaceRoot;
        }

        /** 设置容器内工作区根目录。 */
        public void setWorkspaceRoot(String workspaceRoot) {
            this.workspaceRoot = workspaceRoot;
        }

        /** 返回网络模式。 */
        public String getNetwork() {
            return network;
        }

        /** 设置网络模式。 */
        public void setNetwork(String network) {
            this.network = network;
        }

        /** 返回内存限制。 */
        public Long getMemoryMb() {
            return memoryMb;
        }

        /** 设置内存限制。 */
        public void setMemoryMb(Long memoryMb) {
            this.memoryMb = memoryMb;
        }

        /** 返回 CPU 核数。 */
        public Long getCpuCount() {
            return cpuCount;
        }

        /** 设置 CPU 核数。 */
        public void setCpuCount(Long cpuCount) {
            this.cpuCount = cpuCount;
        }

        /** 返回隔离级别。 */
        public String getIsolationScope() {
            return isolationScope;
        }

        /** 设置隔离级别。 */
        public void setIsolationScope(String isolationScope) {
            this.isolationScope = isolationScope;
        }

        /** 返回是否投影宿主工作区。 */
        public boolean isWorkspaceProjectionEnabled() {
            return workspaceProjectionEnabled;
        }

        /** 设置是否投影宿主工作区。 */
        public void setWorkspaceProjectionEnabled(boolean workspaceProjectionEnabled) {
            this.workspaceProjectionEnabled = workspaceProjectionEnabled;
        }

        /** 返回快照目录。 */
        public String getSnapshotDir() {
            return snapshotDir;
        }

        /** 设置快照目录。 */
        public void setSnapshotDir(String snapshotDir) {
            this.snapshotDir = snapshotDir;
        }
    }
}
