package com.harness.agent.service;

import com.harness.agent.repository.UserRepository;
import com.harness.agent.config.HarnessProperties;
import com.harness.agent.service.GlobalModelService;
import com.harness.agent.kernel.AgentFactory;
import com.harness.agent.kernel.HarnessConfig;
import com.harness.agent.scheduler.SpringTaskAgentScheduler;
import com.harness.agent.service.SystemPromptService;
import com.harness.agent.spi.HarnessMode;
import com.harness.agent.spi.ModelConfig;
import com.harness.agent.spi.WorkspacePermission;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.UserMessage;
import io.agentscope.extensions.scheduler.config.ScheduleConfig;
import io.agentscope.extensions.scheduler.config.ScheduleMode;
import io.agentscope.harness.agent.HarnessAgent;
import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import com.harness.agent.entity.ScheduledTaskEntity;
import com.harness.agent.entity.ScheduledTaskRunEntity;
import com.harness.agent.repository.ScheduledTaskRepository;
import com.harness.agent.repository.ScheduledTaskRunRepository;

/** 定时智能体任务的增删改查与运行时注册。 */
@Service
public class ScheduledTaskService {

	/** 定时任务仓储。 */
    private final ScheduledTaskRepository tasks;
	/** 执行记录仓储。 */
    private final ScheduledTaskRunRepository runs;
	/** 智能体工厂。 */
    private final AgentFactory agentFactory;
	/** Harness 全局配置。 */
    private final HarnessProperties properties;
	/** 进程内定时调度器。 */
    private final SpringTaskAgentScheduler scheduler;
	/** 用户仓储。 */
    private final UserRepository users;
    /** 全局模型配置。 */
    private final GlobalModelService globalModel;
    /** 系统提示词服务。 */
    private final SystemPromptService promptService;

	/** 构造器注入定时任务相关依赖。 */
    public ScheduledTaskService(
            ScheduledTaskRepository tasks,
            ScheduledTaskRunRepository runs,
            @Lazy AgentFactory agentFactory,
            HarnessProperties properties,
            SpringTaskAgentScheduler scheduler,
            UserRepository users,
            GlobalModelService globalModel,
            SystemPromptService promptService) {
        this.tasks = tasks;
        this.runs = runs;
        this.agentFactory = agentFactory;
        this.properties = properties;
        this.scheduler = scheduler;
        this.users = users;
        this.globalModel = globalModel;
        this.promptService = promptService;
    }

	/** 定时任务创建请求。 */
    public record TaskRequest(
            String name,
            String scheduleMode,
            String cronExpression,
            Long intervalSeconds,
            String zoneId,
            String prompt,
            boolean enabled) {}

	/** 定时任务运行记录分页结果。 */
    public record TaskRunPage(
            List<ScheduledTaskRunEntity> items, long total, int page, int size) {}

	/** 创建定时任务，启用时立即注册调度。 */
    public ScheduledTaskEntity create(String username, TaskRequest request) {
        ScheduledTaskEntity task = new ScheduledTaskEntity();
        task.setUsername(username);
        task.setName(request.name());
        task.setScheduleMode(request.scheduleMode());
        task.setCronExpression(request.cronExpression());
        task.setIntervalSeconds(request.intervalSeconds());
        task.setZoneId(request.zoneId());
        task.setPrompt(request.prompt());
        task.setEnabled(request.enabled());
        task.setCreatedAt(Instant.now());
        tasks.save(task);
        if (task.isEnabled()) {
            schedule(task);
        }
        return task;
    }

	/** 查询指定用户的全部定时任务。 */
    public List<ScheduledTaskEntity> list(String username) {
        return tasks.findByUsernameOrderByIdDesc(username);
    }

	/** 取消调度并删除指定用户的定时任务。 */
    public void delete(String username, Long id) {
        ScheduledTaskEntity task = require(username, id);
        scheduler.cancel(taskName(task));
        tasks.delete(task);
    }

	/** 切换任务启用状态：启用时注册调度，停用时取消调度。 */
    public ScheduledTaskEntity toggle(String username, Long id, boolean enabled) {
        ScheduledTaskEntity task = require(username, id);
        task.setEnabled(enabled);
        tasks.save(task);
        if (enabled) {
            schedule(task);
        } else {
            scheduler.cancel(taskName(task));
        }
        return task;
    }

	/** 分页查询指定任务的执行记录，按执行先后倒序返回。 */
    public TaskRunPage runs(String username, Long id, int page, int size) {
        require(username, id);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(50, Math.max(1, size));
        Page<ScheduledTaskRunEntity> result =
                runs.findByTaskIdOrderByIdDesc(id, PageRequest.of(safePage, safeSize));
        return new TaskRunPage(result.getContent(), result.getTotalElements(), safePage, safeSize);
    }

	/** 应用启动后把启用中的任务全部重新注册调度。 */
    @PostConstruct
    public void registerAll() {
        for (ScheduledTaskEntity task : tasks.findByEnabledTrue()) {
            try {
                schedule(task);
            } catch (RuntimeException error) {
                // 单条历史任务配置损坏时只跳过该任务，不能让整个应用启动失败。
                org.slf4j.LoggerFactory.getLogger(ScheduledTaskService.class)
                        .warn("Unable to register scheduled task {}: {}", task.getName(), error.getMessage());
            }
        }
    }

    /** 统一模型配置更新后，注销旧调度并全部按新模型重新注册。 */
    @EventListener
    public void onGlobalModelConfigChanged(GlobalModelConfigChangedEvent event) {
        for (ScheduledTaskEntity task : tasks.findByEnabledTrue()) {
            try {
                scheduler.cancel(taskName(task));
                schedule(task);
            } catch (RuntimeException error) {
                org.slf4j.LoggerFactory.getLogger(ScheduledTaskService.class)
                        .warn("Unable to refresh scheduled task {} after model change: {}", task.getName(), error.getMessage());
            }
        }
    }

	/** 为任务构建智能体、上下文与调度配置并注册到调度器。 */
    private void schedule(ScheduledTaskEntity task) {
        ModelConfig model = globalModel.model();
        var taskUser = users.findByUsername(task.getUsername());
        String workspace =
                taskUser
                        .map(user -> user.getWorkspaceDir())
                        .orElse(properties.getWorkspaceDir());
        String sysPrompt =
                taskUser
                        .map(promptService::current)
                        .orElse(properties.getSysPrompt());
        HarnessConfig config =
                new HarnessConfig(
                        agentName(task),
                        sysPrompt,
                        HarnessMode.fromId(properties.getMode()),
                        model,
                        workspace,
                        properties.getStateDir(),
                        properties.getMaxIters(),
                        properties.getCompactionTrigger(),
                        properties.getCompactionKeep(),
                        properties.getCompactionReserved(),
                        globalModel.compactionModel(),
                        WorkspacePermission.FULL,
                        false,
                        null);
        HarnessAgent agent = agentFactory.create(config);
        RuntimeContext context =
                RuntimeContext.builder()
                        .sessionId(agentName(task))
                        .userId(task.getUsername())
                        .build();
        ScheduleConfig scheduleConfig = buildSchedule(task);
        UserMessage input = new UserMessage(task.getPrompt());
        scheduler.schedule(
                agent,
                context,
                taskName(task),
                scheduleConfig,
                input,
                (msg, err) -> recordRun(task, msg, err));
    }

	/** 根据任务字段构建对应的调度配置。 */
    private ScheduleConfig buildSchedule(ScheduledTaskEntity task) {
        ScheduleMode mode = ScheduleMode.valueOf(task.getScheduleMode());
        if (mode == ScheduleMode.CRON) {
            return ScheduleConfig.builder()
                    .cron(task.getCronExpression())
                    .zoneId(task.getZoneId())
                    .build();
        }
        long millis = (task.getIntervalSeconds() == null ? 60L : task.getIntervalSeconds()) * 1000L;
        if (mode == ScheduleMode.FIXED_RATE) {
            return ScheduleConfig.builder().fixedRate(millis).build();
        }
        return ScheduleConfig.builder().fixedDelay(millis).build();
    }

	/** 记录一次执行结果（成功或失败），完整保存智能体输出以便回看 Markdown 全文。 */
    private void recordRun(ScheduledTaskEntity task, Msg msg, Throwable err) {
        ScheduledTaskRunEntity run = new ScheduledTaskRunEntity();
        run.setTaskId(task.getId());
        run.setRunAt(Instant.now());
        if (err == null) {
            run.setStatus("SUCCESS");
            run.setResultText(msg == null ? "" : msg.getTextContent());
        } else {
            run.setStatus("FAILED");
            run.setResultText(err.getMessage());
        }
        runs.save(run);
    }

	/** 校验并返回属于指定用户的任务，不存在时抛出 404。 */
    private ScheduledTaskEntity require(String username, Long id) {
        return tasks.findByIdAndUsername(id, username)
                .orElseThrow(
                        () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "任务不存在"));
    }

	/** 生成调度器内唯一的任务名。 */
    private String taskName(ScheduledTaskEntity task) {
        return task.getUsername() + ":" + task.getId();
    }

    /** 生成文件系统型 HarnessAgent 状态可安全使用的智能体/会话名称。 */
    private String agentName(ScheduledTaskEntity task) {
        return "scheduled-" + task.getId();
    }

	/** 把文本截断到 4000 字符以内。 */
}

