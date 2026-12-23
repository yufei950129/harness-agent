package com.harness.agent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code harness.*} 全局配置。 */
@ConfigurationProperties(prefix = "harness")
public class HarnessProperties {

    /** 运行模式。 */
    private String mode = "standard";
    /** Agent 名称。 */
    private String agentName = "deepseek-harness";
    /** 系统提示词。 */
    private String sysPrompt = "你是一个基于 AgentScope 的 DeepSeek 智能体，可以调用工具完成任务。";
    /** 默认工作区。 */
    private String workspaceDir = ".agentscope/workspace";
    /** 工作区根目录。 */
    private String workspaceRoot = ".agentscope/workspaces";
    /** Agent 状态存储目录。 */
    private String stateDir = System.getProperty("user.home") + "/.agentscope/sessions";
    /** 轨迹存储目录。 */
    private String trajectoryDir = ".agentscope/trajectory";
    /** 文件变更存储目录。 */
    private String changeDir = ".agentscope/changes";
    /** 最大执行轮数。 */
    private int maxIters = 50;
    /** 上下文压缩触发条数。 */
    private int compactionTrigger = 60;
    /** 压缩后保留条数。 */
    private int compactionKeep = 10;
    /** 压缩预留的上下文余量（token），给输出与系统提示留空间。 */
    private int compactionReserved = 8_000;
    /** 是否启用分布式部署模式。 */
    private Distributed distributed = new Distributed();
    /** Durable 执行配置。 */
    private Durable durable = new Durable();

    /** Durable 执行配置。 */
    public static class Durable {

        /** 是否启用 Durable 执行链路。 */
        private boolean enabled = false;
        /** Durable 会话命名空间。 */
        private String namespace = "harness";
        /** 最大并发执行 Thread 数，0 表示不限制。 */
        private int parallelism = 4;
        /** 事件观察线程数。 */
        private int observerParallelism = 2;
        /** 是否自动初始化 Durable 表结构。 */
        private boolean initializeSchema = true;
        /** 执行租约时长（秒）。 */
        private int leaseSeconds = 30;
        /** 调度轮询间隔（毫秒）。 */
        private long pollMillis = 250;
        /** 释放执行租约后的延迟（毫秒）。 */
        private long releaseMillis = 1_000;
        /** 失败恢复最大重试次数。 */
        private int recoveryMaxRetries = 3;
        /** 失败恢复首次退避（毫秒）。 */
        private long recoveryInitialDelayMillis = 1_000;
        /** 失败恢复最大退避（毫秒）。 */
        private long recoveryMaxDelayMillis = 30_000;
        /** 是否启用 Durable 线程日志膨胀保护。 */
        private boolean journalGuardEnabled = true;
        /** 膨胀保护检查周期（毫秒）。 */
        private long journalGuardIntervalMillis = 60_000;
        /** 单线程持久化日志允许占用的最大字节数。 */
        private long journalMaxBytes = 256L * 1024L * 1024L;
        /** 单线程允许保留的最大快照分片数。 */
        private int journalMaxParts = 10_000;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getNamespace() {
            return namespace;
        }

        public void setNamespace(String namespace) {
            this.namespace = namespace;
        }

        public int getParallelism() {
            return parallelism;
        }

        public void setParallelism(int parallelism) {
            this.parallelism = parallelism;
        }

        public int getObserverParallelism() {
            return observerParallelism;
        }

        public void setObserverParallelism(int observerParallelism) {
            this.observerParallelism = observerParallelism;
        }

        public boolean isInitializeSchema() {
            return initializeSchema;
        }

        public void setInitializeSchema(boolean initializeSchema) {
            this.initializeSchema = initializeSchema;
        }

        public int getLeaseSeconds() {
            return leaseSeconds;
        }

        public void setLeaseSeconds(int leaseSeconds) {
            this.leaseSeconds = Math.max(1, leaseSeconds);
        }

        public long getPollMillis() {
            return pollMillis;
        }

        public void setPollMillis(long pollMillis) {
            this.pollMillis = pollMillis;
        }

        public long getReleaseMillis() {
            return releaseMillis;
        }

        public void setReleaseMillis(long releaseMillis) {
            this.releaseMillis = releaseMillis;
        }

        public int getRecoveryMaxRetries() {
            return recoveryMaxRetries;
        }

        public void setRecoveryMaxRetries(int recoveryMaxRetries) {
            this.recoveryMaxRetries = recoveryMaxRetries;
        }

        public long getRecoveryInitialDelayMillis() {
            return recoveryInitialDelayMillis;
        }

        public void setRecoveryInitialDelayMillis(long recoveryInitialDelayMillis) {
            this.recoveryInitialDelayMillis = recoveryInitialDelayMillis;
        }

        public long getRecoveryMaxDelayMillis() {
            return recoveryMaxDelayMillis;
        }

        public void setRecoveryMaxDelayMillis(long recoveryMaxDelayMillis) {
            this.recoveryMaxDelayMillis = recoveryMaxDelayMillis;
        }

        public boolean isJournalGuardEnabled() {
            return journalGuardEnabled;
        }

        public void setJournalGuardEnabled(boolean journalGuardEnabled) {
            this.journalGuardEnabled = journalGuardEnabled;
        }

        public long getJournalGuardIntervalMillis() {
            return journalGuardIntervalMillis;
        }

        public void setJournalGuardIntervalMillis(long journalGuardIntervalMillis) {
            this.journalGuardIntervalMillis = journalGuardIntervalMillis;
        }

        public long getJournalMaxBytes() {
            return journalMaxBytes;
        }

        public void setJournalMaxBytes(long journalMaxBytes) {
            this.journalMaxBytes = journalMaxBytes;
        }

        public int getJournalMaxParts() {
            return journalMaxParts;
        }

        public void setJournalMaxParts(int journalMaxParts) {
            this.journalMaxParts = journalMaxParts;
        }
    }

    /** 分布式部署配置。 */
    public static class Distributed {

        /** 是否启用分布式模式。 */
        private boolean enabled = false;

        /** 是否启用本机产物扫描（多副本建议关闭）。 */
        private boolean localArtifactScanEnabled = false;

        /** 调度租约时长（秒）。 */
        private int schedulerLeaseSeconds = 300;

        /** 单次定时任务最长执行时间（秒）。 */
        private int schedulerTimeoutSeconds = 1800;

        /** 是否启用基于数据库的计划模式锁。 */
        private boolean databasePlanLockEnabled = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public boolean isLocalArtifactScanEnabled() {
            return localArtifactScanEnabled;
        }

        public void setLocalArtifactScanEnabled(boolean localArtifactScanEnabled) {
            this.localArtifactScanEnabled = localArtifactScanEnabled;
        }

        public int getSchedulerLeaseSeconds() {
            return schedulerLeaseSeconds;
        }

        public void setSchedulerLeaseSeconds(int schedulerLeaseSeconds) {
            this.schedulerLeaseSeconds = Math.max(30, schedulerLeaseSeconds);
        }

        public int getSchedulerTimeoutSeconds() {
            return schedulerTimeoutSeconds;
        }

        public void setSchedulerTimeoutSeconds(int schedulerTimeoutSeconds) {
            this.schedulerTimeoutSeconds = Math.max(60, schedulerTimeoutSeconds);
        }

        public boolean isDatabasePlanLockEnabled() {
            return databasePlanLockEnabled;
        }

        public void setDatabasePlanLockEnabled(boolean databasePlanLockEnabled) {
            this.databasePlanLockEnabled = databasePlanLockEnabled;
        }
    }

    /** 返回运行模式。 */
    public String getMode() {
        return mode;
    }

    /** 设置运行模式。 */
    public void setMode(String mode) {
        this.mode = mode;
    }

    /** 返回 Agent 名称。 */
    public String getAgentName() {
        return agentName;
    }

    /** 设置 Agent 名称。 */
    public void setAgentName(String agentName) {
        this.agentName = agentName;
    }

    /** 返回系统提示词。 */
    public String getSysPrompt() {
        return sysPrompt;
    }

    /** 设置系统提示词。 */
    public void setSysPrompt(String sysPrompt) {
        this.sysPrompt = sysPrompt;
    }

    /** 返回默认工作区。 */
    public String getWorkspaceDir() {
        return workspaceDir;
    }

    /** 设置默认工作区。 */
    public void setWorkspaceDir(String workspaceDir) {
        this.workspaceDir = workspaceDir;
    }

    /** 返回工作区根目录。 */
    public String getWorkspaceRoot() {
        return workspaceRoot;
    }

    /** 设置工作区根目录。 */
    public void setWorkspaceRoot(String workspaceRoot) {
        this.workspaceRoot = workspaceRoot;
    }

    /** 返回状态目录。 */
    public String getStateDir() {
        return stateDir;
    }

    /** 设置状态目录。 */
    public void setStateDir(String stateDir) {
        this.stateDir = stateDir;
    }

    /** 返回轨迹目录。 */
    public String getTrajectoryDir() {
        return trajectoryDir;
    }

    /** 设置轨迹目录。 */
    public void setTrajectoryDir(String trajectoryDir) {
        this.trajectoryDir = trajectoryDir;
    }

    /** 返回文件变更目录。 */
    public String getChangeDir() {
        return changeDir;
    }

    /** 设置文件变更目录。 */
    public void setChangeDir(String changeDir) {
        this.changeDir = changeDir;
    }

    /** 返回最大执行轮数。 */
    public int getMaxIters() {
        return maxIters;
    }

    /** 设置最大执行轮数。 */
    public void setMaxIters(int maxIters) {
        this.maxIters = maxIters;
    }

    /** 返回压缩触发条数。 */
    public int getCompactionTrigger() {
        return compactionTrigger;
    }

    /** 设置压缩触发条数。 */
    public void setCompactionTrigger(int compactionTrigger) {
        this.compactionTrigger = compactionTrigger;
    }

    /** 返回压缩保留条数。 */
    public int getCompactionKeep() {
        return compactionKeep;
    }

    /** 设置压缩保留条数。 */
    public void setCompactionKeep(int compactionKeep) {
        this.compactionKeep = compactionKeep;
    }

    /** 返回压缩预留的上下文余量。 */
    public int getCompactionReserved() {
        return compactionReserved;
    }

    /** 设置压缩预留的上下文余量。 */
    public void setCompactionReserved(int compactionReserved) {
        this.compactionReserved = compactionReserved;
    }

    /** 返回分布式配置。 */
    public Distributed getDistributed() {
        return distributed;
    }

    /** 设置分布式配置。 */
    public void setDistributed(Distributed distributed) {
        this.distributed = distributed;
    }

    /** 返回 Durable 配置。 */
    public Durable getDurable() {
        return durable;
    }

    /** 设置 Durable 配置。 */
    public void setDurable(Durable durable) {
        this.durable = durable;
    }
}
