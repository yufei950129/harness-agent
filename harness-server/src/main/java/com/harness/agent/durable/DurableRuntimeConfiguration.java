package com.harness.agent.durable;

import com.harness.agent.config.HarnessProperties;
import io.agentscope.durable.DurableException;
import io.agentscope.durable.DurableRuntime;
import io.agentscope.durable.DurableTypes.RecoveryPolicy;
import io.agentscope.durable.DurableTypes.ThreadBinding;
import io.agentscope.durable.SessionBackend;
import io.agentscope.durable.codec.agentscope.AgentScopeCheckpoints;
import io.agentscope.extensions.durable.jdbc.PostgresBackend;
import java.time.Duration;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.harness.agent.repository.DurableDefinitionRepository;
import com.harness.agent.service.DurableDefinitionService;

/** 条件化装配 PostgreSQL Durable Runtime；默认关闭时完全不访问其表。 */
@Configuration
@ConditionalOnProperty(prefix = "harness.durable", name = "enabled", havingValue = "true")
public class DurableRuntimeConfiguration {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(DurableRuntimeConfiguration.class);

    /** PostgreSQL Session 后端。 */
    @Bean(destroyMethod = "close")
    public SessionBackend durableSessionBackend(
            DataSource dataSource, HarnessProperties properties) {
        HarnessProperties.Durable value = properties.getDurable();
        return PostgresBackend.builder()
                .dataSource(dataSource)
                .initializeSchema(value.isInitializeSchema())
                .build();
    }

    /** 启动 Durable 调度，并通过销毁顺序先停止 Runtime 再关闭后端。 */
    @Bean(destroyMethod = "close")
    public DurableRuntime durableRuntime(
            SessionBackend backend,
            DurableAgentFactory agentFactory,
            DurableDefinitionService definitions,
            DurableDefinitionRepository definitionRecords,
            DurableSubagentHarnessRegistry harnessRegistry,
            DurableJournalGuard journalGuard,
            HarnessProperties properties) {
        HarnessProperties.Durable value = properties.getDurable();
        DurableRuntime.Builder builder =
                DurableRuntime.builder()
                        .backend(backend)
                        .definitionResolver(
                                (sessionKey, definitionVersion) -> {
                                    String version = version(definitionVersion);
                                    DurableAgentDefinition definition =
                                            definitions.resolve(version);
                                    var adapter =
                                            agentFactory.adapter(
                                                    definition.ownerUsername(), version, definition);
                                    return new ThreadBinding(
                                            harnessRegistry.harnessName(version),
                                            version,
                                            adapter.capabilities().stateVersion());
                                })
                        .checkpoints("harness", AgentScopeCheckpoints::restore)
                        .resolver(
                                "harness",
                                threadSpec -> {
                                    DurableAgentDefinition definition =
                                            definitions.resolve(
                                                    threadSpec.definitionVersion());
                                    return agentFactory.adapter(
                                            definition.ownerUsername(),
                                            threadSpec.definitionVersion(),
                                            definition);
                                })
                        .parallelism(Math.max(0, value.getParallelism()))
                        .observerParallelism(Math.max(1, value.getObserverParallelism()))
                        .pollInterval(Duration.ofMillis(Math.max(1, value.getPollMillis())))
                        .releaseDelay(Duration.ofMillis(Math.max(0, value.getReleaseMillis())))
                        .leaseDuration(Duration.ofSeconds(Math.max(1, value.getLeaseSeconds())))
                        .recoveryPolicy(
                                new RecoveryPolicy(
                                        value.getRecoveryMaxRetries(),
                                        Math.max(1, value.getRecoveryInitialDelayMillis()),
                                        Math.max(
                                                value.getRecoveryInitialDelayMillis(),
                                                value.getRecoveryMaxDelayMillis())))
                        .onError(
                                (session, error) ->
                                        log.error(
                                                "Durable execution failed for {}",
                                                session == null ? "-" : session,
                                                error));
        definitionRecords
                .findAll()
                .forEach(
                        record -> {
                            String version = record.getDefinitionVersion();
                            DurableAgentDefinition definition = definitions.resolve(version);
                            if (!definition.subagents().isEmpty()) {
                                builder.harness(agentFactory.subagentModule(version, definition));
                                harnessRegistry.register(version);
                            }
                        });
        int quarantined = journalGuard.cleanupBeforeStartup();
        if (quarantined > 0) {
            log.warn("Quarantined {} oversized durable thread(s) before runtime startup", quarantined);
        }
        DurableRuntime runtime = builder.build();
        runtime.start();
        log.info(
                "Durable runtime started: namespace={}, parallelism={}, observers={}",
                value.getNamespace(),
                value.getParallelism(),
                value.getObserverParallelism());
        return runtime;
    }

    /** 解析 harness: 前缀的定义版本令牌。 */
    private static String version(String definitionVersion) {
        if (definitionVersion == null || !definitionVersion.startsWith("harness:")) {
            throw new DurableException(
                    DurableException.Code.INVALID,
                    "Durable definition token must start with harness:");
        }
        return definitionVersion.substring("harness:".length());
    }
}

