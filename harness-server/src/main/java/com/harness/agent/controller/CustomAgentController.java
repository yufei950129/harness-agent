package com.harness.agent.controller;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.security.access.prepost.PreAuthorize;
import com.harness.agent.entity.CustomAgentEntity;
import com.harness.agent.service.CustomAgentService;

@RestController
@RequestMapping("/api/agents")
/** 自定义智能体接口。 */
public class CustomAgentController {

    /** 自定义智能体服务。 */
    private final CustomAgentService service;

    /** 注入自定义智能体服务。 */
    public CustomAgentController(CustomAgentService service) {
        this.service = service;
    }

    /** 返回全部自定义智能体。 */
    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermi('agent:custom:manage')")
    public List<CustomAgentEntity> list() {
        return service.list();
    }

    /** 创建自定义智能体。 */
    @PostMapping("/add")
    @PreAuthorize("@ss.hasPermi('agent:custom:add')")
    public CustomAgentEntity create(@RequestBody Map<String, Object> request) {
        try {
            return service.create(request);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    /** 更新自定义智能体。 */
    @PutMapping("/update/{id}")
    @PreAuthorize("@ss.hasPermi('agent:custom:edit')")
    public CustomAgentEntity update(@PathVariable Long id, @RequestBody Map<String, Object> request) {
        try {
            return service.update(id, request);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

    /** 删除自定义智能体。 */
    @DeleteMapping("/remove/{id}")
    @PreAuthorize("@ss.hasPermi('agent:custom:remove')")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

    /** 测试请求体。 */
    record TestRequest(String message) {}

    /** 测试智能体。 */
    @PostMapping("/test/{id}")
    @PreAuthorize("@ss.hasPermi('agent:custom:test')")
    public Map<String, String> test(@PathVariable Long id, @RequestBody TestRequest request) {
        return Map.of("reply", service.test(id, request.message()));
    }
}

