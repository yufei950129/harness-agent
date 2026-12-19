package com.harness.agent.controller;

import com.harness.agent.service.ArchitectureAccessCodeService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** 架构图授权校验接口。 */
@RestController
public class ArchitectureController {

    private final ArchitectureAccessCodeService service;

    public ArchitectureController(ArchitectureAccessCodeService service) {
        this.service = service;
    }

    /** 校验授权码，成功时返回完整架构图页面内容。 */
    @PostMapping("/api/architecture/verify")
    public ArchitectureAccessCodeService.VerifyResult verify(
            @RequestBody(required = false) VerifyRequest request) {
        return service.verify(request == null ? null : request.code());
    }

    public record VerifyRequest(String code) {}
}
