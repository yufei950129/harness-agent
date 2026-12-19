package com.harness.agent.controller;

import com.harness.agent.entity.MyDocumentEntity;
import com.harness.agent.service.MyDocumentService;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/** 用户个人文档库接口。 */
@RestController
@RequestMapping("/api/my-documents")
public class MyDocumentController {

    private final MyDocumentService documents;

    public MyDocumentController(MyDocumentService documents) {
        this.documents = documents;
    }

    /** 从当前用户拥有的聊天产物保存一份独立副本。 */
    @PostMapping("/from-artifact")
    @PreAuthorize("@ss.hasPermi('my:document:list') and @ss.hasPermi('chat:file:read')")
    public DocumentView saveFromArtifact(
            @RequestBody SaveFromArtifactRequest request, Authentication authentication) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请求体不能为空");
        }
        return toView(
                documents.saveFromArtifact(
                        currentUsername(authentication),
                        request.sessionId(),
                        request.artifactId()));
    }

    /** 上传本地可在线编辑文档到个人文档库。 */
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@ss.hasPermi('my:document:upload')")
    public DocumentView upload(
            @RequestParam("file") MultipartFile file, Authentication authentication) {
        return toView(documents.upload(currentUsername(authentication), file));
    }

    /** 分页返回当前用户自己的文档，按最近修改时间倒序。 */
    @GetMapping
    @PreAuthorize("@ss.hasPermi('my:document:list')")
    public PageResponse list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String source,
            Authentication authentication) {
        Page<MyDocumentEntity> result =
                documents.list(currentUsername(authentication), page, size, keyword, source);
        List<DocumentView> items = result.getContent().stream().map(this::toView).toList();
        return new PageResponse(
                items,
                result.getTotalElements(),
                result.getNumber() + 1,
                result.getSize(),
                result.getTotalPages());
    }

    /** 查询单个文档元数据。 */
    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('my:document:open')")
    public DocumentView get(@PathVariable String id, Authentication authentication) {
        return toView(documents.requireOwned(currentUsername(authentication), id));
    }

    /** 内联读取文档内容，供页面查看。 */
    @GetMapping("/{id}/content")
    @PreAuthorize("@ss.hasPermi('my:document:open')")
    public ResponseEntity<StreamingResponseBody> content(
            @PathVariable String id, Authentication authentication) {
        MyDocumentService.OpenedDocument opened =
                documents.openContent(currentUsername(authentication), id);
        return stream(opened, false);
    }

    /** 以附件形式下载个人文档。 */
    @GetMapping("/{id}/download")
    @PreAuthorize("@ss.hasPermi('my:document:download')")
    public ResponseEntity<StreamingResponseBody> download(
            @PathVariable String id, Authentication authentication) {
        MyDocumentService.OpenedDocument opened =
                documents.openContent(currentUsername(authentication), id);
        return stream(opened, true);
    }

    /** 删除当前用户自己的文档。 */
    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('my:document:remove')")
    public ResponseEntity<Void> delete(@PathVariable String id, Authentication authentication) {
        documents.delete(currentUsername(authentication), id);
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<StreamingResponseBody> stream(
            MyDocumentService.OpenedDocument opened, boolean attachment) {
        ContentDisposition disposition =
                (attachment ? ContentDisposition.attachment() : ContentDisposition.inline())
                        .filename(opened.fileName(), StandardCharsets.UTF_8)
                        .build();
        StreamingResponseBody body =
                output -> {
                    try (InputStream input = opened.input()) {
                        input.transferTo(output);
                    }
                };
        return ResponseEntity.ok()
                .contentType(mediaType(opened.contentType()))
                .contentLength(opened.size())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(body);
    }

    private DocumentView toView(MyDocumentEntity entity) {
        return new DocumentView(
                entity.getId(),
                entity.getName(),
                entity.getContentType(),
                resolveSource(entity),
                entity.getSizeBytes(),
                entity.getSha256(),
                entity.getSourceSessionId(),
                entity.getSourceArtifactId(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    private static String resolveSource(MyDocumentEntity entity) {
        if (MyDocumentEntity.SOURCE_AGENT.equals(entity.getSourceType())
                || MyDocumentEntity.SOURCE_LOCAL_UPLOAD.equals(entity.getSourceType())) {
            return entity.getSourceType();
        }
        return entity.getSourceArtifactId() != null && !entity.getSourceArtifactId().isBlank()
                ? MyDocumentEntity.SOURCE_AGENT
                : MyDocumentEntity.SOURCE_LOCAL_UPLOAD;
    }

    private static String currentUsername(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户未登录");
        }
        return authentication.getName();
    }

    private static MediaType mediaType(String value) {
        try {
            return value == null || value.isBlank()
                    ? MediaType.APPLICATION_OCTET_STREAM
                    : MediaType.parseMediaType(value);
        } catch (Exception error) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    public record SaveFromArtifactRequest(String sessionId, String artifactId) {}

    public record DocumentView(
            String id,
            String name,
            String contentType,
            String source,
            long sizeBytes,
            String sha256,
            String sourceSessionId,
            String sourceArtifactId,
            java.time.Instant createdAt,
            java.time.Instant updatedAt) {}

    public record PageResponse(
            List<DocumentView> items,
            long total,
            int page,
            int size,
            int totalPages) {}
}
