package com.harness.agent.controller;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import com.harness.agent.entity.SkillRepositoryType;
import com.harness.agent.service.SkillConfigService;

/** 技能仓库与技能启停的 REST 接口。 */
@RestController
@RequestMapping("/api/skills")
public class SkillController {

	/** 技能配置服务。 */
    private final SkillConfigService service;

	/** 构造器注入技能配置服务。 */
    public SkillController(SkillConfigService service) {
        this.service = service;
    }

	/** 新增技能仓库的请求体。 */
    record AddRequest(String type, String location) {}

	/** 启用/禁用技能的请求体。 */
    record EnabledRequest(boolean enabled) {}

	/** 技能应用范围请求体。 */
    record DefaultRequest(boolean defaultAvailable) {}

	/** 手动创建技能的请求体。 */
    record CreateSkillRequest(
            String name,
            String description,
            String versionNote,
            String content,
            List<SkillResourceRequest> resources,
            List<String> removeResources) {}

	/** 手动技能附件请求体。 */
    record SkillResourceRequest(String path, String content, boolean binary) {}

	/** 返回受支持的技能仓库类型列表。 */
    @GetMapping("/types/list")
    @PreAuthorize("@ss.hasPermi('skill:manage')")
    public List<Map<String, String>> types() {
        return Arrays.stream(SkillRepositoryType.values())
                .map(t -> Map.of("id", t.id(), "label", t.label()))
                .toList();
    }

	/** 查询全部技能仓库。 */
    @GetMapping("/repositories/list")
    @PreAuthorize("@ss.hasPermi('skill:manage')")
    public List<Map<String, Object>> repositories() {
        return service.listRepositories();
    }

	/** 新增技能仓库。 */
    @PostMapping("/repositories/add")
    @PreAuthorize("@ss.hasPermi('skill:repo:add')")
    public Map<String, Object> addRepository(@RequestBody AddRequest request) {
        return service.addRepository(request.type(), request.location());
    }

	/** 按 id 删除技能仓库。 */
    @DeleteMapping("/repositories/remove/{id}")
    @PreAuthorize("@ss.hasPermi('skill:repo:remove')")
    public void deleteRepository(@PathVariable Long id) {
        service.deleteRepository(id);
    }

	/** 查询全部技能。 */
    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermi('skill:manage')")
    public List<Map<String, Object>> skills() {
        return service.listSkills();
    }

	/** 手动创建技能，内容保存到 PostgreSQL。 */
    @PostMapping("/add")
    @PreAuthorize("@ss.hasPermi('skill:add')")
    public Map<String, Object> createManualSkill(@RequestBody CreateSkillRequest request) {
        return service.createManualSkill(
                request.name(),
                request.description(),
                request.versionNote(),
                request.content(),
                toResources(request.resources()));
    }

	/** 查看技能详情与完整内容。 */
    @GetMapping("/detail/{name}")
    @PreAuthorize("@ss.hasPermi('skill:query')")
    public Map<String, Object> skill(@PathVariable String name) {
        return service.getSkillDetail(name);
    }

	/** 修改手动创建技能。 */
    @PutMapping("/update/{name}")
    @PreAuthorize("@ss.hasPermi('skill:edit')")
    public Map<String, Object> updateManualSkill(
            @PathVariable String name, @RequestBody CreateSkillRequest request) {
        return service.updateManualSkill(
                name,
                request.description(),
                request.versionNote(),
                request.content(),
                toResources(request.resources()),
                request.removeResources());
    }

	/** 删除手动创建技能。 */
    @DeleteMapping("/remove/{name}")
    @PreAuthorize("@ss.hasPermi('skill:remove')")
    public void deleteManualSkill(@PathVariable String name) {
        service.deleteManualSkill(name);
    }

	/** 设置技能应用范围。 */
    @PutMapping("/default/{name}")
    @PreAuthorize("@ss.hasPermi('skill:edit')")
    public Map<String, Object> setSkillDefault(
            @PathVariable String name, @RequestBody DefaultRequest request) {
        return service.setSkillDefault(name, request.defaultAvailable());
    }

	/** 按名称设置技能启用/禁用状态。 */
    @PutMapping("/enabled/{name}")
    @PreAuthorize("@ss.hasPermi('skill:enabled')")
    public void setSkillEnabled(@PathVariable String name, @RequestBody EnabledRequest request) {
        service.setSkillEnabled(name, request.enabled());
    }

    /** 请求附件转服务层输入对象。 */
    private List<com.harness.agent.service.SkillConfigService.SkillResourceInput> toResources(
            List<SkillResourceRequest> resources) {
        if (resources == null || resources.isEmpty()) {
            return List.of();
        }
        return resources.stream()
                .map(
                        resource ->
                                new com.harness.agent.service.SkillConfigService
                                        .SkillResourceInput(
                                        resource.path(),
                                        resource.content(),
                                        resource.binary()))
                .toList();
    }
}

