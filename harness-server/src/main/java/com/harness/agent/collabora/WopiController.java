package com.harness.agent.collabora;

import com.harness.agent.config.CollaboraProperties;
import jakarta.servlet.http.HttpServletRequest;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/** 面向 Collabora 内部容器的 WOPI 文件、锁与保存协议。 */
@RestController
@RequestMapping("/api/wopi/files/{fileId}")
public class WopiController {

    private static final String LOCK_HEADER = "X-WOPI-Lock";
    private static final String ITEM_VERSION_HEADER = "X-WOPI-ItemVersion";

    private final WopiTokenService tokens;
    private final CollaboraDocumentService documents;
    private final WopiLockService locks;
    private final CollaboraProperties properties;

    public WopiController(
            WopiTokenService tokens,
            CollaboraDocumentService documents,
            WopiLockService locks,
            CollaboraProperties properties) {
        this.tokens = tokens;
        this.documents = documents;
        this.locks = locks;
        this.properties = properties;
    }

    /** CheckFileInfo。 */
    @GetMapping
    public ResponseEntity<Map<String, Object>> checkFileInfo(
            @PathVariable String fileId,
            @RequestParam(name = "access_token", required = false) String accessToken) {
        WopiTokenService.WopiClaims claims = tokens.verify(accessToken, fileId);
        CollaboraDocumentService.WopiFileInfo info = documents.info(claims);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("BaseFileName", info.fileName());
        result.put("Size", info.size());
        result.put("Version", info.version());
        result.put(
                "LastModifiedTime", Instant.ofEpochMilli(info.lastModifiedMillis()).toString());
        result.put("OwnerId", claims.username());
        result.put("UserId", claims.username());
        result.put("UserFriendlyName", claims.username());
        result.put("UserCanWrite", info.writable());
        result.put("UserCanNotWriteRelative", true);
        result.put("UserCanRename", false);
        result.put("ReadOnly", !info.writable());
        result.put("SupportsUpdate", info.writable());
        result.put("SupportsLocks", true);
        result.put("SupportsGetLock", true);
        result.put(
                "PostMessageOrigin",
                claims.publicOrigin() == null || claims.publicOrigin().isBlank()
                        ? trimSlash(properties.getPublicUrl())
                        : trimSlash(claims.publicOrigin()));
        result.put("DisablePrint", false);
        result.put("DisableExport", false);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.APPLICATION_JSON)
                .body(result);
    }

    /** GetFile。 */
    @GetMapping("/contents")
    public ResponseEntity<StreamingResponseBody> getFile(
            @PathVariable String fileId,
            @RequestParam(name = "access_token", required = false) String accessToken) {
        WopiTokenService.WopiClaims claims = tokens.verify(accessToken, fileId);
        CollaboraDocumentService.OpenedContent opened = documents.openContent(claims);
        StreamingResponseBody body =
                output -> {
                    try (InputStream input = opened.input()) {
                        input.transferTo(output);
                    }
                };
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(mediaType(opened.contentType()))
                .contentLength(opened.size())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline()
                                .filename(opened.fileName(), java.nio.charset.StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(body);
    }

    /** PutFile；只有持有当前编辑锁且带可写令牌的请求才能覆盖权威副本。 */
    @PostMapping("/contents")
    public ResponseEntity<Void> putFile(
            @PathVariable String fileId,
            @RequestParam(name = "access_token", required = false) String accessToken,
            HttpServletRequest request)
            throws IOException {
        WopiTokenService.WopiClaims claims = tokens.verify(accessToken, fileId);
        String override = request.getHeader("X-WOPI-Override");
        if (!"PUT".equalsIgnoreCase(override)) {
            throw new WopiException(HttpStatus.BAD_REQUEST, "不支持的 WOPI 文件操作");
        }
        String lock = request.getHeader(LOCK_HEADER);
        WopiLockService.LockOutcome lockState = locks.check(fileId, lock);
        if (!lockState.acquired()) {
            return conflict(lockState.currentLock(), "文档编辑锁不匹配");
        }
        byte[] content = readBounded(request.getInputStream(), properties.getMaxFileBytes());
        CollaboraDocumentService.SavedContent saved = documents.save(claims, content);
        return ResponseEntity.ok()
                .header(ITEM_VERSION_HEADER, saved.sha256())
                .build();
    }

    /** 文档级 LOCK、GET_LOCK、REFRESH_LOCK、UNLOCK 与 UNLOCK_AND_RELOCK。 */
    @PostMapping
    public ResponseEntity<Void> lockOperation(
            @PathVariable String fileId,
            @RequestParam(name = "access_token", required = false) String accessToken,
            HttpServletRequest request) {
        WopiTokenService.WopiClaims claims = tokens.verify(accessToken, fileId);
        if (!claims.writable()) {
            throw new WopiException(HttpStatus.FORBIDDEN, "当前 WOPI 令牌不可写");
        }
        String operation = upper(request.getHeader("X-WOPI-Override"));
        String requestedLock = request.getHeader(LOCK_HEADER);
        if ("GET_LOCK".equals(operation)) {
            return ResponseEntity.ok().header(LOCK_HEADER, locks.get(fileId)).build();
        }
        WopiLockService.LockOutcome result;
        String successLock = requestedLock == null ? "" : requestedLock;
        result =
                switch (operation) {
                    case "LOCK" -> locks.lock(fileId, requestedLock);
                    case "REFRESH_LOCK" -> locks.refresh(fileId, requestedLock);
                    case "UNLOCK" -> locks.unlock(fileId, requestedLock);
                    case "UNLOCK_AND_RELOCK" -> {
                        String newLock = request.getHeader("X-WOPI-Lock");
                        String oldLock = request.getHeader("X-WOPI-OldLock");
                        successLock = newLock == null ? "" : newLock;
                        yield locks.change(fileId, oldLock, newLock);
                    }
                    default ->
                            throw new WopiException(
                                    HttpStatus.BAD_REQUEST, "不支持的 WOPI 锁操作");
                };
        if (!result.acquired()) {
            return conflict(result.currentLock(), "文档编辑锁冲突");
        }
        return ResponseEntity.ok().header(LOCK_HEADER, successLock).build();
    }

    private static ResponseEntity<Void> conflict(String currentLock, String reason) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .header(LOCK_HEADER, currentLock == null ? "" : currentLock)
                .header("X-WOPI-LockFailureReason", reason)
                .build();
    }

    private static byte[] readBounded(InputStream input, long limit) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        long total = 0;
        int read;
        while ((read = input.read(buffer)) >= 0) {
            if (read == 0) continue;
            total += read;
            if (total > limit) {
                throw new WopiException(HttpStatus.PAYLOAD_TOO_LARGE, "保存内容超过在线编辑大小限制");
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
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

    private static String upper(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private static String trimSlash(String value) {
        return value == null ? "" : value.replaceAll("/+$", "");
    }
}
