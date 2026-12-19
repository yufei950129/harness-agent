package com.harness.agent.scheduler;

import com.harness.agent.spi.ToolProvider;
import com.harness.agent.service.ScheduledTaskService;
import io.agentscope.core.tool.Toolkit;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

/** 注册 {@link SchedulerTool}，使智能体能够在对话中创建定时任务。 */
@Component
public class SchedulerToolProvider implements ToolProvider {

	/** 定时任务服务。 */
    private final ScheduledTaskService taskService;
	/** 构造器注入；任务服务使用 {@code @Lazy} 以打破循环依赖。 */
    public SchedulerToolProvider(@Lazy ScheduledTaskService taskService) {
        this.taskService = taskService;
    }

	/** 返回工具集名称。 */
    @Override
    public String name() {
        return "scheduler-tools";
    }

	/** 把调度工具注册进给定工具包。 */
    @Override
    public void register(Toolkit toolkit) {
        toolkit.registerTool(new SchedulerTool(taskService));
    }
}
