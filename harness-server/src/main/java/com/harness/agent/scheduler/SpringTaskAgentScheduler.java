package com.harness.agent.scheduler;

import com.harness.agent.service.TaskExecutionGuard;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Msg;
import io.agentscope.harness.agent.HarnessAgent;
import io.agentscope.extensions.scheduler.AgentScheduler;
import io.agentscope.extensions.scheduler.BaseScheduleAgentTask;
import io.agentscope.extensions.scheduler.ScheduleAgentTask;
import io.agentscope.extensions.scheduler.config.AgentConfig;
import io.agentscope.extensions.scheduler.config.RuntimeAgentConfig;
import io.agentscope.extensions.scheduler.config.ScheduleConfig;
import io.agentscope.extensions.scheduler.config.ScheduleMode;
import java.time.Duration;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import reactor.core.Disposable;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

/** 基于 Spring {@link TaskScheduler} 的进程内 {@link AgentScheduler} 实现。 */
public class SpringTaskAgentScheduler implements AgentScheduler {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(SpringTaskAgentScheduler.class);

	/** Spring 任务调度器。 */
    private final TaskScheduler taskScheduler;
	/** 多副本执行协调器。 */
    private final TaskExecutionGuard executionGuard;
	/** 数据库租约时长（秒）。 */
    private final int leaseSeconds;
	/** 单次任务最长执行时间（秒）。 */
    private final int timeoutSeconds;
	/** 已注册的调度任务表。 */
    @SuppressWarnings("rawtypes")
    private final ConcurrentMap<String, ScheduleAgentTask> tasks = new ConcurrentHashMap<>();
	/** 每个任务对应的调度 Future，便于取消。 */
    private final ConcurrentMap<String, ScheduledFuture<?>> futures = new ConcurrentHashMap<>();

	/** 构造器注入 Spring 任务调度器与数据库协调器。 */
    public SpringTaskAgentScheduler(
            TaskScheduler taskScheduler,
            TaskExecutionGuard executionGuard,
            int leaseSeconds,
            int timeoutSeconds) {
        this.taskScheduler = taskScheduler;
        this.executionGuard = executionGuard;
        this.leaseSeconds = Math.max(30, leaseSeconds);
        this.timeoutSeconds = Math.max(60, timeoutSeconds);
    }

	/** 注册一个智能体调度任务（无输入消息）。 */
    @Override
    public ScheduleAgentTask schedule(AgentConfig agentConfig, ScheduleConfig scheduleConfig) {
        return scheduleInternal(agentConfig, scheduleConfig, null, null);
    }

	/** 注册一个智能体调度任务，并附带输入消息。 */
    @Override
    public ScheduleAgentTask schedule(AgentConfig agentConfig, ScheduleConfig scheduleConfig, Msg input) {
        return scheduleInternal(agentConfig, scheduleConfig, input, null);
    }

	/** 注册调度任务并传入结果回调。 */
    public ScheduleAgentTask schedule(
            AgentConfig agentConfig,
            ScheduleConfig scheduleConfig,
            Msg input,
            BiConsumer<Msg, Throwable> callback) {
        return scheduleInternal(agentConfig, scheduleConfig, input, callback);
    }

	/** 内部注册逻辑：构建任务、包装执行体并提交给 Spring 调度器。 */
    private ScheduleAgentTask scheduleInternal(
            AgentConfig agentConfig,
            ScheduleConfig scheduleConfig,
            Msg input,
            BiConsumer<Msg, Throwable> callback) {
        RuntimeAgentConfig runtime = toRuntime(agentConfig);
        BaseScheduleAgentTask task = new BaseScheduleAgentTask(runtime, scheduleConfig, this);

        Runnable runnable =
                () -> {
                    executeWithLease(
                            task.getName(),
                            input == null ? task.run() : task.run(input),
                            callback);
                };

        ScheduledFuture<?> future = scheduleRunnable(runnable, scheduleConfig);
        log.info("[scheduler] scheduled task {} mode={} future={}", task.getName(), scheduleConfig.getScheduleMode(), future);
        tasks.put(task.getName(), task);
        if (future != null) {
            futures.put(task.getName(), future);
        }
        return task;
    }

    /**
     * 注册一个支持沙箱能力的 {@link HarnessAgent} 定时任务。
     *
     * <p>智能体由应用侧构建，因此保留与对话一致的文件系统/沙箱、技能、
     * MCP 以及压缩配置。</p>
     */
    public ScheduleAgentTask schedule(
            HarnessAgent agent,
            RuntimeContext context,
            String name,
            ScheduleConfig scheduleConfig,
            Msg input,
            BiConsumer<Msg, Throwable> callback) {
        HarnessScheduleAgentTask task =
                new HarnessScheduleAgentTask(name, agent, context, scheduleConfig, this);
        Runnable runnable =
                () -> {
                    executeWithLease(
                            task.getName(),
                            input == null ? task.run() : task.run(input),
                            callback);
                };

        ScheduledFuture<?> future = scheduleRunnable(runnable, scheduleConfig);
        log.info(
                "[scheduler] scheduled harness task {} mode={} future={}",
                task.getName(),
                scheduleConfig.getScheduleMode(),
                future);
        tasks.put(task.getName(), task);
        if (future != null) {
            futures.put(task.getName(), future);
        }
        return task;
    }

	/** 根据调度模式把执行体提交到 Spring 调度器并返回 Future。 */
    private ScheduledFuture<?> scheduleRunnable(Runnable runnable, ScheduleConfig config) {
        ScheduleMode mode = config.getScheduleMode();
        if (mode == ScheduleMode.CRON) {
            String cron = normalizeCron(config.getCronExpression());
            if (config.getZoneId() != null && !config.getZoneId().isBlank()) {
                return taskScheduler.schedule(
                        runnable, new CronTrigger(cron, TimeZone.getTimeZone(config.getZoneId())));
            }
            return taskScheduler.schedule(runnable, new CronTrigger(cron));
        }
        if (mode == ScheduleMode.FIXED_RATE) {
            log.info("[scheduler] scheduling fixed rate {} ms", config.getFixedRate());
            return taskScheduler.scheduleAtFixedRate(runnable, Duration.ofMillis(config.getFixedRate()));
        }
        if (mode == ScheduleMode.FIXED_DELAY) {
            return taskScheduler.scheduleWithFixedDelay(runnable, Duration.ofMillis(config.getFixedDelay()));
        }
        return null;
    }

    /**
     * 兼容 Quartz 的 7 位 Cron。Spring 只支持秒、分、时、日、月、周的 6 位表达式，
     * 年份字段无法直接表达，因此调度时忽略年份；历史配置仍可正常注册。
     */
    private static String normalizeCron(String expression) {
        String value = expression == null ? "" : expression.trim();
        String[] fields = value.split("\\s+");
        if (fields.length == 7) {
            log.warn("[scheduler] ignoring Quartz year field in cron expression: {}", value);
            return String.join(" ", java.util.Arrays.copyOf(fields, 6));
        }
        return value;
    }

	/** 把 AgentConfig 转换为运行时的 RuntimeAgentConfig。 */
    private RuntimeAgentConfig toRuntime(AgentConfig agentConfig) {
        if (agentConfig instanceof RuntimeAgentConfig runtime) {
            return runtime;
        }
        return RuntimeAgentConfig.builder()
                .name(agentConfig.getName())
                .sysPrompt(agentConfig.getSysPrompt())
                .modelConfig(agentConfig.getModelConfig())
                .build();
    }

	/** 按名称取消并移除任务。 */
    @Override
    public boolean cancel(String name) {
        ScheduledFuture<?> future = futures.remove(name);
        ScheduleAgentTask<?> task = tasks.remove(name);
        boolean cancelled = false;
        if (future != null) {
            cancelled = future.cancel(true);
        }
        return cancelled || task != null;
    }

	/** 按名称获取已注册的任务。 */
    @Override
    public ScheduleAgentTask getScheduledAgent(String name) {
        return tasks.get(name);
    }

	/** 返回全部已注册任务。 */
    @Override
    public List<ScheduleAgentTask> getAllScheduleAgentTasks() {
        return List.copyOf(tasks.values());
    }

	/** 关闭调度器并取消所有任务。 */
    @Override
    public void shutdown() {
        futures.values().forEach(f -> f.cancel(true));
        futures.clear();
        tasks.clear();
    }

	/** 返回调度器类型标识。 */
    @Override
    public String getSchedulerType() {
        return "spring";
    }

    /** 抢占数据库租约后执行任务，保证同一任务在多副本间只执行一次。 */
    private void executeWithLease(
            String taskName,
            Mono<Msg> mono,
            BiConsumer<Msg, Throwable> callback) {
        TaskExecutionGuard.Lease lease =
                executionGuard.acquire(
                        "scheduled-task:" + taskName,
                        Duration.ofSeconds(leaseSeconds));
        if (lease == null) {
            log.info("[scheduler] task {} skipped because another replica owns the lease", taskName);
            return;
        }
        Duration leaseDuration = Duration.ofSeconds(leaseSeconds);
        long renewMillis = Math.max(10_000L, leaseDuration.toMillis() / 3);
        Disposable leaseRenewal =
                Schedulers.boundedElastic()
                        .schedulePeriodically(
                                () -> executionGuard.renew(lease, leaseDuration),
                                renewMillis,
                                renewMillis,
                                TimeUnit.MILLISECONDS);
        AtomicBoolean finished = new AtomicBoolean(false);
        Runnable finish =
                () -> {
                    if (finished.compareAndSet(false, true)) {
                        leaseRenewal.dispose();
                        executionGuard.release(lease);
                    }
                };
        log.info(
                "[scheduler] executing task {} with timeout={}s lease={}s",
                taskName,
                timeoutSeconds,
                leaseSeconds);
        mono.timeout(Duration.ofSeconds(timeoutSeconds))
                .onErrorMap(
                        TimeoutException.class,
                        error -> {
                            TimeoutException timeout =
                                    new TimeoutException(
                                            "定时任务执行超过 "
                                                    + timeoutSeconds
                                                    + " 秒，已终止。请缩短任务步骤或调整 "
                                                    + "HARNESS_SCHEDULER_TIMEOUT_SECONDS");
                            timeout.initCause(error);
                            return timeout;
                        })
                .subscribe(
                        msg -> {
                            finish.run();
                            log.info("[scheduler] task {} completed", taskName);
                            if (callback != null) {
                                callback.accept(msg, null);
                            }
                        },
                        err -> {
                            finish.run();
                            log.error("[scheduler] task {} failed", taskName, err);
                            if (callback != null) {
                                callback.accept(null, err);
                            }
                        });
    }
}
