package com.harness.agent.config;

import com.harness.agent.auth.AuthProperties;
import com.harness.agent.repository.UserRepository;
import com.harness.agent.service.CustomAgentService;
import com.harness.agent.kernel.AgentFactory;
import com.harness.agent.kernel.HarnessConfig;
import com.harness.agent.kernel.McpConfigProvider;
import com.harness.agent.kernel.SandboxSpecProvider;
import com.harness.agent.kernel.SkillConfigProvider;
import com.harness.agent.kernel.ToolPipelineMiddleware;
import com.harness.agent.service.AgentCache;
import com.harness.agent.service.ChatGroupService;
import com.harness.agent.service.HarnessService;
import com.harness.agent.service.SystemPromptService;
import com.harness.agent.service.KnowledgeRetriever;
import com.harness.agent.scheduler.SpringTaskAgentScheduler;
import com.harness.agent.spi.HarnessMode;
import com.harness.agent.spi.FileChangeStore;
import com.harness.agent.spi.ModelConfig;
import com.harness.agent.spi.ModelProvider;
import com.harness.agent.spi.PermissionPolicyProvider;
import com.harness.agent.spi.ToolProvider;
import com.harness.agent.spi.TrajectoryStore;
import com.harness.agent.spi.WorkspacePermission;
import com.harness.agent.service.SessionService;
import com.harness.agent.skill.SkillProperties;
import com.harness.agent.repository.ExecutionLeaseRepository;
import com.harness.agent.repository.FileChangeEntityRepository;
import com.harness.agent.repository.JpaFileChangeStore;
import com.harness.agent.repository.JpaTrajectoryStore;
import com.harness.agent.service.PostgresTaskExecutionGuard;
import com.harness.agent.service.TaskExecutionGuard;
import com.harness.agent.service.ArtifactStorageService;
import com.harness.agent.repository.TrajectoryRecordRepository;
import io.agentscope.core.middleware.MiddlewareBase;
import io.agentscope.core.state.AgentStateStore;
import io.agentscope.core.state.JsonFileAgentStateStore;
import io.agentscope.extensions.jdbc.JdbcDistributedStore;
import java.nio.file.Paths;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.transaction.PlatformTransactionManager;
import com.harness.agent.service.GlobalModelService;

/** 装配插件依赖图，并暴露组装好的 Agent 相关 Bean。 */
@Configuration
@EnableScheduling
@EnableConfigurationProperties({
    HarnessProperties.class,
    AuthProperties.class,
    SkillProperties.class,
    SandboxProperties.class,
    StorageProperties.class,
    RagProperties.class,
    CollaboraProperties.class,
    VoiceProperties.class,
    DigitalHumanProperties.class,
    GaussianSceneTrainingProperties.class
})
public class HarnessAutoConfiguration {

    /** 创建轨迹存储。 */
    @Bean
    public TrajectoryStore trajectoryStore(TrajectoryRecordRepository repository) {
        return new JpaTrajectoryStore(repository);
    }

    /** 创建文件变更存储。 */
    @Bean
    public FileChangeStore fileChangeStore(FileChangeEntityRepository repository) {
        return new JpaFileChangeStore(repository);
    }

    /** 创建工具流水线中间件。 */
    @Bean
    public ToolPipelineMiddleware toolPipelineMiddleware(FileChangeStore changeStore) {
        return new ToolPipelineMiddleware(changeStore);
    }

    /** 创建基础 Harness 配置。 */
    @Bean
    public HarnessConfig harnessConfig(HarnessProperties hp, GlobalModelService globalModel) {
        ModelConfig model = globalModel.model();
        return new HarnessConfig(
                hp.getAgentName(),
                hp.getSysPrompt(),
                HarnessMode.fromId(hp.getMode()),
                model,
                hp.getWorkspaceDir(),
                hp.getStateDir(),
                hp.getMaxIters(),
                hp.getCompactionTrigger(),
                hp.getCompactionKeep(),
                hp.getCompactionReserved(),
                globalModel.compactionModel(),
                WorkspacePermission.FULL,
                false,
                null);
    }

    /** 创建 Agent 工厂，根据配置选择本地 JSON 状态或 PostgreSQL 分布式状态。 */
    @Bean
    public AgentFactory distributedAgentFactory(
            List<ModelProvider> models,
            List<ToolProvider> tools,
            List<PermissionPolicyProvider> permissions,
            List<MiddlewareBase> middlewares,
            SkillConfigProvider skillConfigProvider,
            McpConfigProvider mcpConfigProvider,
            SandboxSpecProvider sandboxSpecProvider,
            HarnessProperties props,
            DataSource dataSource) {
        HarnessProperties.Distributed distributed = props.getDistributed();
        if (!distributed.isEnabled()) {
            return new AgentFactory(
                    models,
                    tools,
                    permissions,
                    middlewares,
                    skillConfigProvider,
                    mcpConfigProvider,
                    sandboxSpecProvider,
                    new JsonFileAgentStateStore(Paths.get(props.getStateDir())),
                    null);
        }
        JdbcDistributedStore store = JdbcDistributedStore.create(dataSource);
        return new AgentFactory(
                models,
                tools,
                permissions,
                middlewares,
                skillConfigProvider,
                mcpConfigProvider,
                sandboxSpecProvider,
                null,
                store);
    }

    /** 创建 Agent 缓存。 */
    @Bean
    public AgentCache agentCache(AgentFactory factory, HarnessConfig config) {
        return new AgentCache(factory, config);
    }

    /** 创建流式服务。 */
    @Bean
    public HarnessService harnessService(
            AgentCache agents,
            TrajectoryStore store,
            FileChangeStore changeStore,
            ArtifactStorageService artifactStorage,
            UserRepository users,
            SessionService sessionService,
            ChatGroupService chatGroupService,
            SystemPromptService promptService,
            CustomAgentService customAgentService,
            KnowledgeRetriever knowledgeRetriever,
            TaskExecutionGuard executionGuard,
            HarnessProperties props,
            GlobalModelService globalModel) {
        return new HarnessService(
                agents,
                store,
                changeStore,
                artifactStorage,
                users,
                sessionService,
                chatGroupService,
                promptService,
                customAgentService,
                knowledgeRetriever,
                executionGuard,
                props.getDistributed(),
                props.getDurable().isEnabled(),
                globalModel);
    }

    /** 创建 Spring 定时任务线程池。 */
    @Bean
    public ThreadPoolTaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(4);
        scheduler.setThreadNamePrefix("scheduled-task-");
        scheduler.initialize();
        return scheduler;
    }

    /** 创建多副本执行协调器。 */
    @Bean
    public TaskExecutionGuard taskExecutionGuard(
            ExecutionLeaseRepository repository,
            PlatformTransactionManager transactionManager) {
        return new PostgresTaskExecutionGuard(repository, transactionManager);
    }

    /** 创建数据库协调的 Agent 调度器。 */
    @Bean
    public SpringTaskAgentScheduler springTaskAgentScheduler(
            ThreadPoolTaskScheduler taskScheduler,
            TaskExecutionGuard executionGuard,
            HarnessProperties props) {
        return new SpringTaskAgentScheduler(
                taskScheduler,
                executionGuard,
                props.getDistributed().getSchedulerLeaseSeconds(),
                props.getDistributed().getSchedulerTimeoutSeconds());
    }
}

