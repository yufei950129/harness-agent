package com.harness.agent.controller;

import com.harness.agent.config.SandboxProperties;
import com.harness.agent.service.SandboxConfigService;
import com.harness.agent.entity.ChatSessionEntity;
import com.harness.agent.service.SessionService;
import com.harness.agent.spi.FileChange;
import com.harness.agent.service.ArtifactStorageService;
import com.harness.agent.service.OfficePreviewConverter;
import com.harness.agent.entity.FileChangeEntity;
import com.harness.agent.repository.FileChangeEntityRepository;
import io.minio.GetObjectResponse;
import io.minio.StatObjectResponse;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/** 会话工作区文件与 MinIO 产物接口。 */
@RestController
@RequestMapping("/api/sessions/{sessionId}")
public class SessionFileController {

    /** 支持预览转换的 Office 文档扩展名。 */
    private static final Set<String> OFFICE_EXTENSIONS =
            Set.of("pptx", "ppt", "docx", "doc", "xlsx", "xls", "odt", "odp", "ods", "rtf");
    /** 预览转换缓存目录。 */
    private static final Path PREVIEW_CACHE =
            Path.of(System.getProperty("java.io.tmpdir"), "harness-artifact-preview");

    /** 会话服务。 */
    private final SessionService sessions;
    /** 文件变更与产物记录仓库。 */
    private final FileChangeEntityRepository changes;
    /** MinIO 产物存储服务。 */
    private final ArtifactStorageService storage;
    /** 沙箱配置服务。 */
    private final SandboxConfigService sandboxConfig;
    /** Office 文档转 PDF 转换器。 */
    private final OfficePreviewConverter previewConverter;

    /** 注入会话、产物与沙箱相关依赖。 */
    public SessionFileController(
            SessionService sessions,
            FileChangeEntityRepository changes,
            ArtifactStorageService storage,
            SandboxProperties sandboxProperties,
            SandboxConfigService sandboxConfig) {
        this.sessions = sessions;
        this.changes = changes;
        this.storage = storage;
        this.sandboxConfig = sandboxConfig;
        this.previewConverter = new OfficePreviewConverter(sandboxProperties);
    }

    /** 只列出当前用户、当前会话工作区内的文件。 */
    @GetMapping("/files/list")
    @PreAuthorize("@ss.hasPermi('chat:file:read')")
    public List<Map<String, String>> files(
            @PathVariable String sessionId, @RequestParam(required = false) String q) {
        ChatSessionEntity session = requireSession(sessionId);
        Path root = Path.of(session.getWorkspaceDir()).toAbsolutePath().normalize();
        if (!Files.isDirectory(root)) return List.of();
        String query = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<Map<String, String>> result = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(root, 12)) {
            walk.filter(Files::isRegularFile)
                    .filter(path -> !isIgnored(root, path))
                    .map(path -> root.relativize(path).toString().replace('\\', '/'))
                    .filter(rel -> query.isEmpty() || rel.toLowerCase(Locale.ROOT).contains(query))
                    .sorted()
                    .limit(100)
                    .forEach(
                            rel -> {
                                Map<String, String> file = new LinkedHashMap<>();
                                file.put("name", rel.substring(rel.lastIndexOf('/') + 1));
                                file.put("rel", rel);
                                file.put("path", rel);
                                result.add(file);
                            });
        } catch (IOException error) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "读取会话文件失败", error);
        }
        return result;
    }

    /** 把当前会话工作区中已存在、但尚未登记的交付物补录为 MinIO 产物。 */
    @PostMapping("/files/register")
    @PreAuthorize("@ss.hasPermi('chat:file:read')")
    public FileChange register(
            @PathVariable String sessionId, @RequestBody Map<String, String> body) {
        ChatSessionEntity session = requireSession(sessionId);
        String relativePath = body.getOrDefault("path", "").replace('\\', '/').trim();
        while (relativePath.startsWith("/")) relativePath = relativePath.substring(1);
        if (relativePath.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "产物路径不能为空");
        }
        Path workspace =
                Path.of(session.getWorkspaceDir()).toAbsolutePath().normalize();
        Path file = resolveInsideWorkspace(workspace, relativePath);
        String logicalPath = workspace.relativize(file).toString().replace('\\', '/');
        return sandboxConfig.registerArtifact(
                currentUsername(), sessionId, logicalPath, file);
    }

    /** 流式读取产物内容。 */
    @GetMapping("/artifacts/content/{artifactId}")
    @PreAuthorize("@ss.hasPermi('chat:file:read')")
    public ResponseEntity<StreamingResponseBody> content(
            @PathVariable String sessionId, @PathVariable String artifactId) {
        ResolvedArtifact artifact = resolveArtifact(sessionId, artifactId);
        return streamObject(artifact, false);
    }

    /** 下载产物附件。 */
    @GetMapping("/artifacts/download/{artifactId}")
    @PreAuthorize("@ss.hasPermi('chat:file:read')")
    public ResponseEntity<StreamingResponseBody> download(
            @PathVariable String sessionId, @PathVariable String artifactId) {
        ResolvedArtifact artifact = resolveArtifact(sessionId, artifactId);
        return streamObject(artifact, true);
    }

    /** 鉴权后预览 PDF；Office 文档先转换 PDF，再流式返回。 */
    @GetMapping("/artifacts/preview/{artifactId}")
    @PreAuthorize("@ss.hasPermi('chat:file:read')")
    public ResponseEntity<StreamingResponseBody> preview(
            @PathVariable String sessionId, @PathVariable String artifactId) {
        ResolvedArtifact artifact = resolveArtifact(sessionId, artifactId);
        String extension = extensionOf(artifact.path());
        if ("pdf".equals(extension)) {
            return streamObject(artifact, false);
        }
        if (!OFFICE_EXTENSIONS.contains(extension)) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "该格式不支持服务端预览");
        }
        Path pdf = convertToPdf(artifact, extension);
        try {
            long length = Files.size(pdf);
            StreamingResponseBody body =
                    output -> {
                        try (InputStream input = Files.newInputStream(pdf)) {
                            input.transferTo(output);
                        }
                    };
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .contentLength(length)
                    .header(
                            HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.inline().filename("preview.pdf").build().toString())
                    .body(body);
        } catch (IOException error) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "读取预览失败", error);
        }
    }

    /** 按指定附件或内联方式流式返回 MinIO 对象。 */
    private ResponseEntity<StreamingResponseBody> streamObject(
            ResolvedArtifact artifact, boolean attachment) {
        StatObjectResponse stat = storage.stat(artifact.objectKey());
        String fileName = fileName(artifact.path());
        ContentDisposition disposition =
                (attachment ? ContentDisposition.attachment() : ContentDisposition.inline())
                        .filename(fileName, StandardCharsets.UTF_8)
                        .build();
        StreamingResponseBody body =
                output -> {
                    try (GetObjectResponse input = storage.open(artifact.objectKey())) {
                        input.transferTo(output);
                    }
                };
        return ResponseEntity.ok()
                .contentType(mediaType(stat.contentType()))
                .contentLength(stat.size())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(body);
    }

    /** 解析产物存储位置；历史产物会先迁移登记到 MinIO。 */
    private ResolvedArtifact resolveArtifact(String sessionId, String artifactId) {
        ChatSessionEntity session = requireSession(sessionId);
        String username = currentUsername();
        FileChangeEntity entity =
                artifactId.startsWith("legacy-")
                        ? changes.findByIdAndNamespaceAndSessionId(
                                        parseLegacyId(artifactId), username, sessionId)
                                .orElseThrow(() -> notFound("产物不存在"))
                        : changes.findFirstByNamespaceAndSessionIdAndArtifactIdOrderBySeqDescIdDesc(
                                        username, sessionId, artifactId)
                                .orElseThrow(() -> notFound("产物不存在"));

        if (entity.getObjectKey() == null || entity.getObjectKey().isBlank()) {
            Path workspace =
                    Path.of(session.getWorkspaceDir()).toAbsolutePath().normalize();
            Path local = resolveInsideWorkspace(workspace, entity.getPath());
            String relativePath =
                    workspace.relativize(local).toString().replace('\\', '/');
            String storedId =
                    entity.getArtifactId() == null || entity.getArtifactId().isBlank()
                            ? artifactId
                            : entity.getArtifactId();
            ArtifactStorageService.StoredObject stored =
                    storage.storeArtifact(username, sessionId, relativePath, local, storedId);
            entity.setPath(relativePath);
            entity.setArtifactId(stored.artifactId());
            entity.setObjectKey(stored.objectKey());
            entity.setSizeBytes(stored.size());
            entity.setSha256(stored.sha256());
            changes.save(entity);
        }
        return new ResolvedArtifact(
                entity.getPath(), entity.getObjectKey(), entity.getArtifactId(), entity.getSha256());
    }

    /** 在会话工作区内解析逻辑路径，防止越权访问。 */
    private Path resolveInsideWorkspace(Path workspace, String logicalPath) {
        if (logicalPath == null || logicalPath.isBlank()) {
            throw notFound("产物路径为空");
        }
        Path candidate = Path.of(logicalPath);
        List<Path> candidates =
                candidate.isAbsolute()
                        ? List.of(candidate.toAbsolutePath().normalize())
                        : List.of(
                                candidate.toAbsolutePath().normalize(),
                                workspace.resolve(candidate).toAbsolutePath().normalize());
        for (Path resolved : candidates) {
            if (resolved.startsWith(workspace) && Files.isRegularFile(resolved)) {
                return resolved;
            }
        }
        throw notFound("历史产物文件不在当前会话工作区");
    }

    /** 将 Office 文档转换为 PDF 供在线预览。 */
    private Path convertToPdf(ResolvedArtifact artifact, String extension) {
        Path work =
                PREVIEW_CACHE.resolve(
                        hash(
                                artifact.objectKey()
                                        + ":"
                                        + artifact.artifactId()
                                        + ":"
                                        + (artifact.version() == null ? "" : artifact.version())));
        Path input = work.resolve("input." + extension);
        Path output = work.resolve("input.pdf");
        try {
            Files.createDirectories(work);
            if (OfficePreviewConverter.isUsable(output)) return output;
            try (GetObjectResponse object = storage.open(artifact.objectKey())) {
                Files.copy(object, input, StandardCopyOption.REPLACE_EXISTING);
            }
            return previewConverter.convert(work, input, output, extension);
        } catch (ResponseStatusException error) {
            throw error;
        } catch (Exception error) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "生成文档预览失败", error);
        }
    }

    /** 校验并返回当前用户拥有的会话。 */
    private ChatSessionEntity requireSession(String sessionId) {
        return sessions.findOwned(currentUsername(), sessionId)
                .orElseThrow(() -> notFound("会话不存在"));
    }

    /** 解析旧版产物标识中的数字 ID。 */
    private long parseLegacyId(String value) {
        try {
            return Long.parseLong(value.substring("legacy-".length()));
        } catch (NumberFormatException error) {
            throw notFound("产物不存在");
        }
    }

    /** 判断路径是否属于版本库或构建产物等忽略目录。 */
    private boolean isIgnored(Path root, Path file) {
        String rel = root.relativize(file).toString().replace('\\', '/');
        return rel.startsWith(".git/")
                || rel.contains("/.git/")
                || rel.startsWith("node_modules/")
                || rel.contains("/node_modules/")
                || rel.startsWith("target/")
                || rel.contains("/target/")
                || rel.startsWith("dist/")
                || rel.contains("/dist/");
    }

    /** 安全解析 Content-Type，失败时回退二进制流。 */
    private MediaType mediaType(String value) {
        try {
            return value == null || value.isBlank()
                    ? MediaType.APPLICATION_OCTET_STREAM
                    : MediaType.parseMediaType(value);
        } catch (Exception error) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    /** 从路径中提取文件名。 */
    private String fileName(String path) {
        String normalized = path.replace('\\', '/');
        int index = normalized.lastIndexOf('/');
        return index >= 0 ? normalized.substring(index + 1) : normalized;
    }

    /** 提取小写文件扩展名。 */
    private String extensionOf(String path) {
        String name = fileName(path);
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }

    /** 计算用于缓存目录名的截断 SHA-256。 */
    private String hash(String value) {
        try {
            byte[] digest =
                    MessageDigest.getInstance("SHA-256")
                            .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < 12; i += 1) {
                result.append(String.format("%02x", digest[i]));
            }
            return result.toString();
        } catch (Exception error) {
            return Integer.toHexString(value.hashCode());
        }
    }

    /** 获取当前登录用户名。 */
    private String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication == null ? null : authentication.getName();
    }

    /** 构造 404 响应异常。 */
    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    /** 已解析产物：工作区相对路径、对象键与产物 ID。 */
    private record ResolvedArtifact(
            String path, String objectKey, String artifactId, String version) {}
}
