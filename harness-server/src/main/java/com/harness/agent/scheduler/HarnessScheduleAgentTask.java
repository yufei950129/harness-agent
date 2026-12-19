package com.harness.agent.scheduler;

import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Msg;
import io.agentscope.extensions.scheduler.AgentScheduler;
import io.agentscope.extensions.scheduler.ScheduleAgentTask;
import io.agentscope.extensions.scheduler.config.ScheduleConfig;
import io.agentscope.harness.agent.HarnessAgent;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import reactor.core.publisher.Mono;

/** 由支持沙箱能力的 {@link HarnessAgent} 支撑的定时调度任务。 */
public class HarnessScheduleAgentTask implements ScheduleAgentTask<Msg> {

	/** 任务唯一标识。 */
    private final String id = UUID.randomUUID().toString();
	/** 任务名称。 */
    private final String name;
	/** 实际执行任务的智能体。 */
    private final HarnessAgent agent;
	/** 任务运行时的上下文。 */
    private final RuntimeContext context;
	/** 调度配置。 */
    private final ScheduleConfig scheduleConfig;
	/** 所属调度器，用于取消任务。 */
    private final AgentScheduler scheduler;
	/** 任务是否已被取消。 */
    private final AtomicBoolean cancelled = new AtomicBoolean(false);
	/** 已执行次数计数。 */
    private final AtomicLong executionCount = new AtomicLong(0);

	/** 构造定时任务，保存名称、智能体、上下文、调度配置与调度器。 */
    public HarnessScheduleAgentTask(
            String name,
            HarnessAgent agent,
            RuntimeContext context,
            ScheduleConfig scheduleConfig,
            AgentScheduler scheduler) {
        this.name = name;
        this.agent = agent;
        this.context = context;
        this.scheduleConfig = scheduleConfig;
        this.scheduler = scheduler;
    }

	/** 返回任务唯一标识。 */
    @Override
    public String getId() {
        return id;
    }

	/** 返回任务名称。 */
    @Override
    public String getName() {
        return name;
    }

	/** 执行任务：把输入消息交给智能体处理，取消后调用会返回错误。 */
    @Override
    public Mono<Msg> run(Msg... inputs) {
        if (cancelled.get()) {
            return Mono.error(new IllegalStateException("Task is cancelled: " + name));
        }
        List<Msg> messages =
                inputs == null || inputs.length == 0 ? List.of() : Arrays.asList(inputs);
        executionCount.incrementAndGet();
        return agent.call(messages, context);
    }

	/** 取消任务，并在调度器中注销。 */
    @Override
    public void cancel() {
        cancelled.set(true);
        scheduler.cancel(name);
    }

	/** 返回调度配置。 */
    public ScheduleConfig getScheduleConfig() {
        return scheduleConfig;
    }

	/** 返回累计执行次数。 */
    public long getExecutionCount() {
        return executionCount.get();
    }
}
