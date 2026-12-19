package com.harness.agent.collabora;

import com.harness.agent.auth.LoginUser;
import com.harness.agent.config.CollaboraProperties;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 浏览器创建 Collabora 编辑会话的鉴权入口。 */
@RestController
@RequestMapping("/api/collabora")
public class CollaboraController {

    private final CollaboraProperties properties;
    private final CollaboraDiscoveryService discovery;
    private final CollaboraDocumentService documents;
    private final WopiTokenService tokens;

    public CollaboraController(
            CollaboraProperties properties,
            CollaboraDiscoveryService discovery,
            CollaboraDocumentService documents,
            WopiTokenService tokens) {
        this.properties = properties;
        this.discovery = discovery;
        this.documents = documents;
        this.tokens = tokens;
    }

    /** 前端据此决定是否显示 LibreOffice 在线编辑入口。 */
    @GetMapping("/config")
    public Map<String, Object> config() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("enabled", properties.isEnabled());
        result.put(
                "editableExtensions",
                properties.getEditableExtensions().stream().sorted(Comparator.naturalOrder()).toList());
        result.put("maxFileBytes", properties.getMaxFileBytes());
        return result;
    }

    /** 为单个产物签发行级权限、单文件范围、短时有效的 Collabora 启动参数。 */
    @PostMapping("/files/{artifactId}/session")
    @PreAuthorize("@ss.hasPermi('chat:file:read')")
    public LaunchResponse open(
            @PathVariable String artifactId,
            @RequestBody OpenRequest request,
            Authentication authentication,
            HttpServletRequest httpRequest) {
        if (!properties.isEnabled()) {
            throw new WopiException(HttpStatus.SERVICE_UNAVAILABLE, "在线 Office 编辑尚未启用");
        }
        if (request == null || request.sessionId() == null || request.sessionId().isBlank()) {
            throw new WopiException(HttpStatus.BAD_REQUEST, "缺少会话 ID");
        }
        LoginUser loginUser =
                authentication != null && authentication.getPrincipal() instanceof LoginUser principal
                        ? principal
                        : null;
        String username =
                loginUser == null ? authentication == null ? null : authentication.getName() : loginUser.getUsername();
        String displayName =
                loginUser == null || loginUser.getNickname() == null || loginUser.getNickname().isBlank()
                        ? username
                        : loginUser.getNickname();
        if (username == null || username.isBlank()) {
            throw new WopiException(HttpStatus.UNAUTHORIZED, "用户未登录");
        }
        CollaboraDocumentService.EditableDocument document =
                documents.requireEditable(username, request.sessionId(), artifactId);
        String publicOrigin = resolvePublicOrigin(httpRequest);
        String browserBase =
                properties.getBrowserBaseUrl() == null
                                || properties.getBrowserBaseUrl().isBlank()
                        ? publicOrigin
                        : trimTrailingSlash(properties.getBrowserBaseUrl());
        String actionUrl = discovery.editUrl(document.extension(), browserBase);
        String fileId = CollaboraDocumentService.fileId(request.sessionId(), artifactId);
        WopiTokenService.IssuedToken issued =
                tokens.issue(
                        fileId,
                        request.sessionId(),
                        artifactId,
                        username,
                        document.size() <= properties.getMaxFileBytes(),
                        publicOrigin);
        String wopiSrc =
                trimTrailingSlash(properties.getWopiBaseUrl())
                        + "/files/"
                        + URLEncoder.encode(fileId, StandardCharsets.UTF_8);
        return new LaunchResponse(
                true,
                actionUrl,
                wopiSrc,
                issued.token(),
                issued.expiresAtMillis(),
                document.fileName(),
                username,
                displayName,
                "{}",
                publicOrigin);
    }

    /** 为当前用户自己的个人文档创建 Collabora 编辑会话。 */
    @PostMapping("/my-documents/{documentId}/session")
    @PreAuthorize("@ss.hasPermi('my:document:open')")
    public LaunchResponse openMyDocument(
            @PathVariable String documentId,
            Authentication authentication,
            HttpServletRequest httpRequest) {
        if (!properties.isEnabled()) {
            throw new WopiException(HttpStatus.SERVICE_UNAVAILABLE, "在线 Office 编辑尚未启用");
        }
        LoginUser loginUser =
                authentication != null && authentication.getPrincipal() instanceof LoginUser principal
                        ? principal
                        : null;
        String username =
                loginUser == null
                        ? authentication == null ? null : authentication.getName()
                        : loginUser.getUsername();
        String displayName =
                loginUser == null
                                || loginUser.getNickname() == null
                                || loginUser.getNickname().isBlank()
                        ? username
                        : loginUser.getNickname();
        if (username == null || username.isBlank()) {
            throw new WopiException(HttpStatus.UNAUTHORIZED, "用户未登录");
        }
        CollaboraDocumentService.EditableDocument document =
                documents.requireMyDocumentEditable(username, documentId);
        String publicOrigin = resolvePublicOrigin(httpRequest);
        String browserBase =
                properties.getBrowserBaseUrl() == null
                                || properties.getBrowserBaseUrl().isBlank()
                        ? publicOrigin
                        : trimTrailingSlash(properties.getBrowserBaseUrl());
        String actionUrl = discovery.editUrl(document.extension(), browserBase);
        String fileId = CollaboraDocumentService.myDocumentFileId(documentId);
        WopiTokenService.IssuedToken issued =
                tokens.issue(
                        fileId,
                        "",
                        documentId,
                        username,
                        document.size() <= properties.getMaxFileBytes(),
                        publicOrigin,
                        WopiTokenService.ResourceType.MY_DOCUMENT);
        String wopiSrc =
                trimTrailingSlash(properties.getWopiBaseUrl())
                        + "/files/"
                        + URLEncoder.encode(fileId, StandardCharsets.UTF_8);
        return new LaunchResponse(
                true,
                actionUrl,
                wopiSrc,
                issued.token(),
                issued.expiresAtMillis(),
                document.fileName(),
                username,
                displayName,
                "{}",
                publicOrigin);
    }

    /** 为知识库中可在线编辑的 Office 文档创建 Collabora 编辑会话。 */
    @PostMapping("/knowledge-documents/{knowledgeBaseId}/documents/{documentId}/session")
    @PreAuthorize("@ss.hasPermi('knowledge:edit')")
    public LaunchResponse openKnowledgeDocument(
            @PathVariable Long knowledgeBaseId,
            @PathVariable Long documentId,
            Authentication authentication,
            HttpServletRequest httpRequest) {
        if (!properties.isEnabled()) {
            throw new WopiException(HttpStatus.SERVICE_UNAVAILABLE, "在线 Office 编辑尚未启用");
        }
        LoginUser loginUser =
                authentication != null && authentication.getPrincipal() instanceof LoginUser principal
                        ? principal
                        : null;
        String username =
                loginUser == null
                        ? authentication == null ? null : authentication.getName()
                        : loginUser.getUsername();
        String displayName =
                loginUser == null
                                || loginUser.getNickname() == null
                                || loginUser.getNickname().isBlank()
                        ? username
                        : loginUser.getNickname();
        if (username == null || username.isBlank()) {
            throw new WopiException(HttpStatus.UNAUTHORIZED, "用户未登录");
        }
        CollaboraDocumentService.EditableDocument document =
                documents.requireKnowledgeDocumentEditable(
                        username, knowledgeBaseId, documentId);
        String publicOrigin = resolvePublicOrigin(httpRequest);
        String browserBase =
                properties.getBrowserBaseUrl() == null
                                || properties.getBrowserBaseUrl().isBlank()
                        ? publicOrigin
                        : trimTrailingSlash(properties.getBrowserBaseUrl());
        String actionUrl = discovery.editUrl(document.extension(), browserBase);
        String fileId =
                CollaboraDocumentService.knowledgeDocumentFileId(knowledgeBaseId, documentId);
        WopiTokenService.IssuedToken issued =
                tokens.issue(
                        fileId,
                        String.valueOf(knowledgeBaseId),
                        String.valueOf(documentId),
                        username,
                        document.size() <= properties.getMaxFileBytes(),
                        publicOrigin,
                        WopiTokenService.ResourceType.KNOWLEDGE_DOCUMENT);
        String wopiSrc =
                trimTrailingSlash(properties.getWopiBaseUrl())
                        + "/files/"
                        + URLEncoder.encode(fileId, StandardCharsets.UTF_8);
        return new LaunchResponse(
                true,
                actionUrl,
                wopiSrc,
                issued.token(),
                issued.expiresAtMillis(),
                document.fileName(),
                username,
                displayName,
                "{}",
                publicOrigin);
    }

    /** 已配置生产源站时优先使用；本地 IDE 则从浏览器的 Origin/Referer 推导公开地址。 */
    private String resolvePublicOrigin(HttpServletRequest request) {
        String configured = trimTrailingSlash(properties.getPublicUrl());
        if (!configured.isBlank()) return configured;
        String origin = normalizeOrigin(request.getHeader("Origin"));
        if (!origin.isBlank()) return origin;
        String referer = normalizeOrigin(request.getHeader("Referer"));
        if (!referer.isBlank()) return referer;
        String scheme = request.getHeader("X-Forwarded-Proto");
        if (scheme == null || scheme.isBlank()) scheme = request.getScheme();
        return normalizeOrigin(scheme + "://" + request.getHeader("Host"));
    }

    private static String normalizeOrigin(String candidate) {
        if (candidate == null || candidate.isBlank() || "null".equals(candidate)) return "";
        try {
            URI uri = URI.create(candidate.trim());
            if (uri.getScheme() == null
                    || !(uri.getScheme().equalsIgnoreCase("http")
                            || uri.getScheme().equalsIgnoreCase("https"))
                    || uri.getRawAuthority() == null
                    || uri.getRawAuthority().isBlank()) {
                return "";
            }
            return uri.getScheme().toLowerCase(Locale.ROOT) + "://" + uri.getRawAuthority();
        } catch (IllegalArgumentException error) {
            return "";
        }
    }

    private static String trimTrailingSlash(String value) {
        return value == null ? "" : value.replaceAll("/+$", "");
    }

    public record OpenRequest(String sessionId) {}

    public record LaunchResponse(
            boolean enabled,
            String actionUrl,
            String wopiSrc,
            String accessToken,
            long accessTokenTtl,
            String fileName,
            String userId,
            String userName,
            String ui,
            String publicOrigin) {}
}
