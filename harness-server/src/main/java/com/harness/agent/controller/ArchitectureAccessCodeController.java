package com.harness.agent.controller;

import com.harness.agent.service.ArchitectureAccessCodeService;
import java.util.List;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 运维管理中的架构图授权码管理接口。 */
@RestController
@RequestMapping("/api/system/access-codes")
public class ArchitectureAccessCodeController {

    private final ArchitectureAccessCodeService service;

    public ArchitectureAccessCodeController(ArchitectureAccessCodeService service) {
        this.service = service;
    }

    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermi('system:access-code:list')")
    public List<ArchitectureAccessCodeService.AccessCodeView> list() {
        return service.list();
    }

    @PostMapping("/add")
    @PreAuthorize("@ss.hasPermi('system:access-code:add')")
    public ArchitectureAccessCodeService.AccessCodeView create(
            @RequestBody(required = false) ArchitectureAccessCodeService.CreateInput input,
            Authentication authentication) {
        return service.create(
                input == null ? new ArchitectureAccessCodeService.CreateInput(null) : input,
                authentication == null ? "system" : authentication.getName());
    }

    @PutMapping("/{id}/enabled")
    @PreAuthorize("@ss.hasPermi('system:access-code:edit')")
    public ArchitectureAccessCodeService.AccessCodeView setEnabled(
            @PathVariable Long id,
            @RequestBody(required = false) ArchitectureAccessCodeService.SetEnabledInput input) {
        return service.setEnabled(id, input != null && Boolean.TRUE.equals(input.enabled()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('system:access-code:remove')")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
