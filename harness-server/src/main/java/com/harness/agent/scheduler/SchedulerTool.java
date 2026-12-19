package com.harness.agent.scheduler;

import com.harness.agent.entity.ScheduledTaskEntity;
import com.harness.agent.service.ScheduledTaskService;
import com.harness.agent.service.ScheduledTaskService.TaskRequest;
import io.agentscope.core.agent.RuntimeContext;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;

/** 让智能体在对话过程中创建定时任务的工具。 */
public class SchedulerTool {

	/** 定时任务服务。 */
    private final ScheduledTaskService taskService;
	/** 构造工具并注入依赖。 */
    public SchedulerTool(ScheduledTaskService taskService) {
        this.taskService = taskService;
    }

	/**
	 * 创建定时任务工具方法：由智能体在适当时机调用。
	 *
	 * @param ctx 运行时上下文，用于识别当前用户
	 * @param name 任务名称
	 * @param scheduleMode 调度方式（CRON/FIXED_RATE/FIXED_DELAY）
	 * @param cronExpression cron 表达式
	 * @param intervalSeconds 固定间隔秒数
	 * @param prompt 触发时执行的提示词
	 * @return 创建结果提示文本
	 */
    @Tool(
            name = "create_scheduled_task",
            description =
                    "创建一个定时任务：到设定时间/间隔时，由智能体自动执行给定的提示词。"
                            + "当用户要求「每天/每周/几点帮我做某事」「定时执行」时调用。")
    public String createScheduledTask(
            RuntimeContext ctx,
            @ToolParam(name = "name", description = "任务名称，简短描述，例如「每日早报」") String name,
            @ToolParam(
                            name = "schedule_mode",
                            description = "调度方式：CRON（用 cron 表达式）/ FIXED_RATE（固定间隔）/ FIXED_DELAY（固定延迟）")
                    String scheduleMode,
            @ToolParam(
                            name = "cron_expression",
                            description = "cron 表达式，例如「0 0 9 * * ?」表示每天 9 点；schedule_mode=CRON 时必填",
                            required = false)
                    String cronExpression,
            @ToolParam(
                            name = "interval_seconds",
                            description = "间隔秒数；schedule_mode=FIXED_RATE/FIXED_DELAY 时必填",
                            required = false)
                    Long intervalSeconds,
            @ToolParam(name = "prompt", description = "任务触发时发给智能体执行的提示词") String prompt) {

        String username = ctx == null ? null : ctx.getUserId();
        if (username == null || username.isBlank()) {
            return "创建失败：无法识别当前用户。";
        }
        if (prompt == null || prompt.isBlank()) {
            return "创建失败：缺少任务执行的提示词。";
        }

        String mode = scheduleMode == null || scheduleMode.isBlank() ? "CRON" : scheduleMode.toUpperCase();

        ScheduledTaskEntity task =
                taskService.create(
                        username,
                        new TaskRequest(
                                name == null || name.isBlank() ? "定时任务" : name,
                                mode,
                                cronExpression,
                                intervalSeconds,
                                null,
                                prompt,
                                true));

        return "已创建定时任务「"
                + task.getName()
                + "」(id="
                + task.getId()
                + "，调度："
                + mode
                + ")，可在「定时任务」页面查看。";
    }
}
