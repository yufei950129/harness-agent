package com.harness.agent.controller;

import com.harness.agent.service.ChatGroupService;
import com.harness.agent.service.ChatGroupService.ChatGroupInfo;
import java.util.List;
import java.util.Map;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;

/** 当前用户的私有对话分组接口。 */
@RestController
@RequestMapping("/api/chat-groups")
public class ChatGroupController {

    /** 对话分组服务。 */
    private final ChatGroupService service;

    /** 注入对话分组服务。 */
    public ChatGroupController(ChatGroupService service) {
        this.service = service;
    }

    /** 返回当前用户的分组列表。 */
    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermi('chat:group:manage')")
    public List<ChatGroupInfo> list() {
        return service.list(currentUsername());
    }

    /** 创建对话分组。 */
    @PostMapping("/add")
    @PreAuthorize("@ss.hasPermi('chat:group:manage')")
    public ChatGroupInfo create(@RequestBody Map<String, String> body) {
        return service.create(currentUsername(), body.get("name"));
    }

    /** 重命名对话分组。 */
    @PutMapping("/update/{groupId}")
    @PreAuthorize("@ss.hasPermi('chat:group:edit')")
    public ChatGroupInfo update(
            @PathVariable String groupId, @RequestBody Map<String, String> body) {
        return service.update(currentUsername(), groupId, body.get("name"));
    }

    /** 设置或取消分组置顶。 */
    @PutMapping("/pin/{groupId}")
    @PreAuthorize("@ss.hasPermi('agent:chat:pin')")
    public ChatGroupInfo updatePinned(
            @PathVariable String groupId, @RequestBody Map<String, Object> body) {
        return service.updatePinned(
                currentUsername(), groupId, Boolean.TRUE.equals(body.get("pinned")));
    }

    /** 归档或恢复分组内聊天。 */
    @PutMapping("/archive/{groupId}")
    @PreAuthorize("@ss.hasPermi('agent:chat:archive')")
    public void archiveChats(
            @PathVariable String groupId, @RequestBody Map<String, Object> body) {
        service.archiveChats(
                currentUsername(), groupId, Boolean.TRUE.equals(body.get("archived")));
    }

    /** 删除对话分组。 */
    @DeleteMapping("/remove/{groupId}")
    @PreAuthorize("@ss.hasPermi('chat:group:remove')")
    public void remove(@PathVariable String groupId) {
        service.remove(currentUsername(), groupId);
    }

    /** 获取当前登录用户名。 */
    private String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }
}
