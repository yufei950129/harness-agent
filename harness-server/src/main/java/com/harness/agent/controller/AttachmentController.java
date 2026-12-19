package com.harness.agent.controller;

import com.harness.agent.service.AttachmentService;
import com.harness.agent.service.AttachmentService.UploadedAttachment;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/** 聊天附件上传接口；文件本体保存到 MinIO。 */
@RestController
@RequestMapping("/api")
public class AttachmentController {

    /** 聊天附件服务。 */
    private final AttachmentService attachments;

    /** 注入附件服务。 */
    public AttachmentController(AttachmentService attachments) {
        this.attachments = attachments;
    }

    /** 上传聊天附件并返回元数据。 */
    @PostMapping(
            value = "/attachments/upload",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@ss.hasPermi('chat:attachment:upload')")
    public UploadedAttachment upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam("sessionId") String sessionId) {
        String username = currentUsername();
        if (username == null || username.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "未登录");
        }
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "附件不能为空");
        }
        return attachments.upload(username, sessionId, file);
    }

    /** 获取当前登录用户名。 */
    private String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }
}
