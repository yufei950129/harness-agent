package com.harness.agent.controller;

import com.harness.agent.service.ScheduledTaskService.TaskRequest;
import com.harness.agent.service.ScheduledTaskService.TaskRunPage;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import com.harness.agent.entity.ScheduledTaskEntity;
import com.harness.agent.entity.ScheduledTaskRunEntity;
import com.harness.agent.service.ScheduledTaskService;

/** 定时任务的 REST 接口。 */
@RestController
@RequestMapping("/api/tasks")
public class ScheduledTaskController {

	/** 定时任务服务。 */
    private final ScheduledTaskService service;

	/** 构造器注入定时任务服务。 */
    public ScheduledTaskController(ScheduledTaskService service) {
        this.service = service;
    }

	/** 为当前登录用户创建定时任务。 */
    @PostMapping("/add")
    @PreAuthorize("@ss.hasPermi('task:add')")
    public ScheduledTaskEntity create(@RequestBody TaskRequest request) {
        return service.create(currentUsername(), request);
    }

	/** 查询当前登录用户的全部定时任务。 */
    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermi('task:manage')")
    public List<ScheduledTaskEntity> list() {
        return service.list(currentUsername());
    }

	/** 删除当前登录用户的指定定时任务。 */
    @DeleteMapping("/remove/{id}")
    @PreAuthorize("@ss.hasPermi('task:remove')")
    public void delete(@PathVariable Long id) {
        service.delete(currentUsername(), id);
    }

	/** 切换指定定时任务的启用状态。 */
    @PutMapping("/enabled/{id}")
    @PreAuthorize("@ss.hasPermi('task:edit')")
    public ScheduledTaskEntity toggle(@PathVariable Long id, @RequestBody Map<String, Boolean> body) {
        return service.toggle(currentUsername(), id, Boolean.TRUE.equals(body.get("enabled")));
    }

	/** 分页查询指定定时任务的执行记录。 */
    @GetMapping("/runs/{id}")
    @PreAuthorize("@ss.hasPermi('task:query')")
    public TaskRunPage runs(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "8") int size) {
        return service.runs(currentUsername(), id, page, size);
    }

	/** 从安全上下文中解析当前登录用户名。 */
    private String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }
}

