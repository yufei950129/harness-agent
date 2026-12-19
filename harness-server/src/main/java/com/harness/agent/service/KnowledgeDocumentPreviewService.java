package com.harness.agent.service;

import com.harness.agent.config.SandboxProperties;
import com.harness.agent.service.ArtifactStorageService;
import io.minio.GetObjectResponse;
import io.minio.StatObjectResponse;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import com.harness.agent.entity.KnowledgeDocumentEntity;

/** 鉴权后从 MinIO 读取知识库原文档，并为 Office 文档生成 PDF 预览。 */
@Service
public class KnowledgeDocumentPreviewService {

    /** 支持预览转换的 Office 文档扩展名。 */
    private static final Set<String> OFFICE_EXTENSIONS =
            Set.of("pptx", "ppt", "docx", "doc", "xlsx", "xls", "odt", "odp", "ods", "rtf");
    /** 预览转换缓存目录。 */
    private static final Path PREVIEW_CACHE =
            Path.of(System.getProperty("java.io.tmpdir"), "harness-kb-preview");

    /** MinIO 对象存储服务。 */
    private final ArtifactStorageService storage;
    /** Office 文档转 PDF 转换器。 */
    private final OfficePreviewConverter previewConverter;

    /** 注入对象存储与沙箱配置。 */
    public KnowledgeDocumentPreviewService(
            ArtifactStorageService storage, SandboxProperties sandboxProperties) {
        this.storage = storage;
        this.previewConverter = new OfficePreviewConverter(sandboxProperties);
    }

    /** 流式返回文档原文或附件下载。 */
    public ResponseEntity<StreamingResponseBody> content(
            KnowledgeDocumentEntity document, boolean attachment) {
        StatObjectResponse stat = storage.stat(document.getObjectKey());
        StreamingResponseBody body =
                output -> {
                    try (GetObjectResponse input = storage.open(document.getObjectKey())) {
                        input.transferTo(output);
                    }
                };
        return ResponseEntity.ok()
                .contentType(mediaType(stat.contentType()))
                .contentLength(stat.size())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        (attachment
                                        ? ContentDisposition.attachment()
                                        : ContentDisposition.inline())
                                .filename(document.getName(), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(body);
    }

    /** 返回文档预览：Office 文档转 PDF，其余直接内联返回。 */
    public ResponseEntity<StreamingResponseBody> preview(KnowledgeDocumentEntity document) {
        String extension = extensionOf(document.getName());
        if ("pdf".equals(extension) || !OFFICE_EXTENSIONS.contains(extension)) {
            return content(document, false);
        }
        Path pdf = convertToPdf(document, extension);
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
                            ContentDisposition.inline()
                                    .filename("preview.pdf")
                                    .build()
                                    .toString())
                    .body(body);
        } catch (Exception error) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "读取预览失败", error);
        }
    }

    /** 将 Office 文档转换为 PDF 供在线预览。 */
    private Path convertToPdf(KnowledgeDocumentEntity document, String extension) {
        String key = String.valueOf(document.getId()) + ":" + document.getSha256();
        Path work = PREVIEW_CACHE.resolve(hash(key));
        Path input = work.resolve("input." + extension);
        Path output = work.resolve("input.pdf");
        try {
            Files.createDirectories(work);
            if (OfficePreviewConverter.isUsable(output)) return output;
            try (GetObjectResponse object = storage.open(document.getObjectKey())) {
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

    /** 安全解析 Content-Type，失败时回退二进制流。 */
    private static MediaType mediaType(String value) {
        try {
            return value == null || value.isBlank()
                    ? MediaType.APPLICATION_OCTET_STREAM
                    : MediaType.parseMediaType(value);
        } catch (Exception error) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }

    /** 提取小写文件扩展名。 */
    private static String extensionOf(String fileName) {
        String name = fileName == null ? "" : fileName;
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    }

    /** 计算用于缓存目录名的截断 SHA-256。 */
    private static String hash(String value) {
        try {
            byte[] digest =
                    java.security.MessageDigest.getInstance("SHA-256")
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
}

