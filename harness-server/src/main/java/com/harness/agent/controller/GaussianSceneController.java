package com.harness.agent.controller;

import com.harness.agent.gaussian.GaussianSceneService;
import io.minio.GetObjectResponse;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/** 业务用户查看已发布 3D 高斯泼溅实景空间的接口。 */
@RestController
@RequestMapping("/api/gaussian-scenes")
public class GaussianSceneController {

    private final GaussianSceneService scenes;

    public GaussianSceneController(GaussianSceneService scenes) {
        this.scenes = scenes;
    }

    @GetMapping
    @PreAuthorize("@ss.hasPermi('gaussian-scene:list')")
    public List<GaussianSceneService.SceneView> list(
            @RequestParam(required = false) String keyword) {
        return scenes.listPublished(keyword);
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('gaussian-scene:view')")
    public GaussianSceneService.SceneView get(@PathVariable String id) {
        return scenes.getPublished(id);
    }

    @GetMapping("/{id}/asset")
    @PreAuthorize("@ss.hasPermi('gaussian-scene:view')")
    public ResponseEntity<StreamingResponseBody> asset(@PathVariable String id) {
        GaussianSceneService.AssetContent asset = scenes.openPublishedAsset(id);
        return stream(asset);
    }

    static ResponseEntity<StreamingResponseBody> stream(
            GaussianSceneService.AssetContent asset) {
        GetObjectResponse response = asset.input();
        StreamingResponseBody body =
                output -> {
                    try (InputStream input = response) {
                        input.transferTo(output);
                    }
                };
        ContentDisposition disposition =
                ContentDisposition.inline()
                        .filename(asset.fileName(), StandardCharsets.UTF_8)
                        .build();
        return ResponseEntity.ok()
                .contentType(safeMediaType(asset.contentType()))
                .contentLength(asset.size())
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(body);
    }

    private static MediaType safeMediaType(String value) {
        try {
            return value == null || value.isBlank()
                    ? MediaType.APPLICATION_OCTET_STREAM
                    : MediaType.parseMediaType(value);
        } catch (RuntimeException error) {
            return MediaType.APPLICATION_OCTET_STREAM;
        }
    }
}
