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
import com.harness.agent.entity.McpServerEntity;
import com.harness.agent.service.McpConfigService;
import com.harness.agent.service.McpConnectionTester;

/** MCP 服务器配置的 REST 接口。 */
@RestController
@RequestMapping("/api/mcp")
public class McpController {

    /** MCP 配置服务。 */
    private final McpConfigService service;
    /** MCP 连接测试服务。 */
    private final McpConnectionTester connectionTester;

	/** 通过构造器注入 MCP 配置服务。 */
    public McpController(
            McpConfigService service, McpConnectionTester connectionTester) {
        this.service = service;
        this.connectionTester = connectionTester;
    }

	/** 查询全部 MCP 服务器。 */
    @GetMapping("/servers/list")
    @PreAuthorize("@ss.hasPermi('mcp:manage')")
    public List<McpServerEntity> servers() {
        return service.list();
    }

	/** 新增 MCP 服务器，参数非法时返回 400 错误。 */
    @PostMapping("/servers/add")
    @PreAuthorize("@ss.hasPermi('mcp:add')")
    public McpServerEntity add(@RequestBody Map<String, Object> request) {
        try {
            return service.add(request);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

	/** 修改 MCP 服务配置，名称保持不变。 */
    @PutMapping("/servers/update/{id}")
    @PreAuthorize("@ss.hasPermi('mcp:edit')")
    public McpServerEntity update(
            @PathVariable Long id, @RequestBody Map<String, Object> request) {
        try {
            return service.update(id, request);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }

	/** 按 id 删除 MCP 服务器。 */
    @DeleteMapping("/servers/remove/{id}")
    @PreAuthorize("@ss.hasPermi('mcp:remove')")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }

	/** 启用或停用 MCP 服务。 */
    @PutMapping("/servers/enabled/{id}")
    @PreAuthorize("@ss.hasPermi('mcp:enabled')")
    public McpServerEntity setEnabled(
            @PathVariable Long id, @RequestBody Map<String, Object> body) {
        boolean enabled = Boolean.TRUE.equals(body.get("enabled"));
        return service.setEnabled(id, enabled);
    }

	/** 设置普通对话是否默认使用该 MCP 服务。 */
    @PutMapping("/servers/default-tool/{id}")
    @PreAuthorize("@ss.hasPermi('mcp:edit')")
    public McpServerEntity setDefaultTool(
            @PathVariable Long id, @RequestBody Map<String, Object> body) {
        boolean defaultTool = Boolean.TRUE.equals(body.get("defaultTool"));
        return service.setDefaultTool(id, defaultTool);
    }

	/** 查看已保存 MCP 服务注册的全部工具。 */
    @PostMapping("/servers/tools/{id}")
    @PreAuthorize("@ss.hasPermi('mcp:query')")
    public McpConnectionTester.TestResult tools(@PathVariable Long id) {
        return connectionTester.test(service.require(id));
    }

	/** 在保存前测试连接并拉取服务注册的工具。 */
    @PostMapping("/test/connection")
    @PreAuthorize("@ss.hasPermi('mcp:test')")
    public McpConnectionTester.TestResult test(
            @RequestBody Map<String, Object> request) {
        return connectionTester.test(request);
    }
}

