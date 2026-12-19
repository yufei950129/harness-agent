package com.harness.agent.controller;

import com.harness.agent.service.KnowledgeBaseService.CreateRequest;
import com.harness.agent.service.KnowledgeBaseService.DocumentView;
import com.harness.agent.service.KnowledgeBaseService.DocumentPage;
import com.harness.agent.service.KnowledgeBaseService.DocumentChunkView;
import com.harness.agent.service.KnowledgeBaseService.KnowledgeBaseView;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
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
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import org.springframework.security.access.prepost.PreAuthorize;
import com.harness.agent.service.KnowledgeBaseService;
import com.harness.agent.service.KnowledgeDocumentPreviewService;

/** 当前用户的私有知识库接口。 */
@RestController
@RequestMapping("/api/knowledge-bases")
public class KnowledgeBaseController {

    /** 知识库管理服务。 */
    private final KnowledgeBaseService knowledgeBases;
    /** 文档预览与下载服务。 */
    private final KnowledgeDocumentPreviewService previews;

    /** 注入知识库与预览服务。 */
    public KnowledgeBaseController(
            KnowledgeBaseService knowledgeBases,
            KnowledgeDocumentPreviewService previews) {
        this.knowledgeBases = knowledgeBases;
        this.previews = previews;
    }

    /** 返回当前用户可见的知识库列表。 */
    @GetMapping("/list")
    @PreAuthorize("@ss.hasPermi('knowledge:manage')")
    public List<KnowledgeBaseView> list() {
        return knowledgeBases.list(currentUsername());
    }

    /** 创建知识库。 */
    @PostMapping("/add")
    @PreAuthorize("@ss.hasPermi('knowledge:add')")
    public KnowledgeBaseView create(@RequestBody CreateRequest request) {
        return knowledgeBases.create(currentUsername(), request);
    }

    /** 删除知识库及其文档。 */
    @DeleteMapping("/remove/{knowledgeBaseId}")
    @PreAuthorize("@ss.hasPermi('knowledge:remove')")
    public void delete(@PathVariable Long knowledgeBaseId) {
        knowledgeBases.delete(currentUsername(), knowledgeBaseId);
    }

    /** 分页返回知识库文档。 */
    @GetMapping("/{knowledgeBaseId}/documents/list")
    @PreAuthorize("@ss.hasPermi('knowledge:manage')")
    public DocumentPage documents(
            @PathVariable Long knowledgeBaseId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return knowledgeBases.pageDocuments(
                currentUsername(), knowledgeBaseId, page, size);
    }

    /** 分页返回全部可见文档，支持知识库与关键字过滤。 */
    @GetMapping("/documents/list")
    @PreAuthorize("@ss.hasPermi('knowledge:manage')")
    public DocumentPage allDocuments(
            @RequestParam(required = false) Long knowledgeBaseId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String q) {
        return knowledgeBases.pageAllDocuments(
                currentUsername(), knowledgeBaseId, page, size, q);
    }

    /** 上传文档到指定知识库。 */
    @PostMapping(
            value = "/{knowledgeBaseId}/documents/add",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@ss.hasPermi('knowledge:upload')")
    public DocumentView upload(
            @PathVariable Long knowledgeBaseId,
            @RequestParam("file") MultipartFile file) {
        return knowledgeBases.upload(currentUsername(), knowledgeBaseId, file);
    }

    /** 删除知识库文档。 */
    @DeleteMapping("/{knowledgeBaseId}/documents/remove/{documentId}")
    @PreAuthorize("@ss.hasPermi('knowledge:remove')")
    public void deleteDocument(
            @PathVariable Long knowledgeBaseId, @PathVariable Long documentId) {
        knowledgeBases.deleteDocument(currentUsername(), knowledgeBaseId, documentId);
    }

    /** 重新解析并建立文档索引，支持扫描 PDF 改用 OCR 后修复历史片段。 */
    @PostMapping("/{knowledgeBaseId}/documents/reindex/{documentId}")
    @PreAuthorize("@ss.hasPermi('knowledge:reindex')")
    public DocumentView reindexDocument(
            @PathVariable Long knowledgeBaseId, @PathVariable Long documentId) {
        return knowledgeBases.requeueDocument(
                currentUsername(), knowledgeBaseId, documentId);
    }

    /** 流式返回文档原始内容。 */
    @GetMapping("/{knowledgeBaseId}/documents/content/{documentId}")
    @PreAuthorize("@ss.hasPermi('knowledge:query')")
    public ResponseEntity<StreamingResponseBody> documentContent(
            @PathVariable Long knowledgeBaseId, @PathVariable Long documentId) {
        return previews.content(
                knowledgeBases.requireDocument(
                        currentUsername(), knowledgeBaseId, documentId),
                false);
    }

    /** 流式下载文档原始文件。 */
    @GetMapping("/{knowledgeBaseId}/documents/download/{documentId}")
    @PreAuthorize("@ss.hasPermi('knowledge:download')")
    public ResponseEntity<StreamingResponseBody> downloadDocument(
            @PathVariable Long knowledgeBaseId, @PathVariable Long documentId) {
        return previews.content(
                knowledgeBases.requireDocument(
                        currentUsername(), knowledgeBaseId, documentId),
                true);
    }

    /** 流式返回文档在线预览。 */
    @GetMapping("/{knowledgeBaseId}/documents/preview/{documentId}")
    @PreAuthorize("@ss.hasPermi('knowledge:query')")
    public ResponseEntity<StreamingResponseBody> previewDocument(
            @PathVariable Long knowledgeBaseId, @PathVariable Long documentId) {
        return previews.preview(
                knowledgeBases.requireDocument(
                        currentUsername(), knowledgeBaseId, documentId));
    }

    /** 返回文档向量分块内容。 */
    @GetMapping("/{knowledgeBaseId}/documents/chunks/{documentId}")
    @PreAuthorize("@ss.hasPermi('knowledge:query')")
    public List<DocumentChunkView> chunks(
            @PathVariable Long knowledgeBaseId, @PathVariable Long documentId) {
        return knowledgeBases.listDocumentChunks(
                currentUsername(), knowledgeBaseId, documentId);
    }

    /** 启用或禁用文档检索。 */
    @PutMapping("/{knowledgeBaseId}/documents/enabled/{documentId}")
    @PreAuthorize("@ss.hasPermi('knowledge:enabled')")
    public DocumentView setDocumentEnabled(
            @PathVariable Long knowledgeBaseId,
            @PathVariable Long documentId,
            @RequestBody java.util.Map<String, Object> body) {
        boolean enabled = Boolean.TRUE.equals(body.get("enabled"));
        return knowledgeBases.setDocumentEnabled(
                currentUsername(), knowledgeBaseId, documentId, enabled);
    }

    /** 获取当前登录用户名。 */
    private String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "未登录");
        }
        return authentication.getName();
    }
}

