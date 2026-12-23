package com.harness.agent.controller;

import com.harness.agent.config.GaussianSceneTrainingProperties;
import com.harness.agent.gaussian.GaussianSceneJobService;
import com.harness.agent.gaussian.GaussianSceneService;
import io.minio.GetObjectResponse;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/** 受共享令牌保护的本地 3DGS 训练桥，仅供线上后端经花生壳回连本机 GPU。 */
@RestController
@RequestMapping("/api/internal/gaussian-training")
public class GaussianTrainingBridgeController {

    private static final String TOKEN_HEADER = "X-Harness-Bridge-Token";

    private final GaussianSceneJobService jobs;
    private final GaussianSceneService scenes;
    private final GaussianSceneTrainingProperties properties;

    public GaussianTrainingBridgeController(
            GaussianSceneJobService jobs,
            GaussianSceneService scenes,
            GaussianSceneTrainingProperties properties) {
        this.jobs = jobs;
        this.scenes = scenes;
        this.properties = properties;
    }

    @PostMapping(value = "/jobs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public GaussianSceneJobService.JobView submit(
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @RequestPart("video") MultipartFile video,
            @RequestParam("name") String name,
            @RequestParam(value = "description", required = false) String description) {
        authorize(token);
        return jobs.submit(
                new GaussianSceneJobService.VideoJobInput(
                        name, description, null, null, null, true, 0),
                video,
                "online-bridge");
    }

    @GetMapping("/jobs/{id}")
    public GaussianSceneJobService.JobView job(
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @PathVariable String id) {
        authorize(token);
        return jobs.get(id);
    }

    @PostMapping("/jobs/{id}/cancel")
    public GaussianSceneJobService.JobView cancel(
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @PathVariable String id) {
        authorize(token);
        return jobs.cancel(id);
    }

    @GetMapping("/jobs/{id}/asset")
    public ResponseEntity<StreamingResponseBody> asset(
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @PathVariable String id) {
        authorize(token);
        GaussianSceneJobService.JobView job = jobs.get(id);
        if (job.sceneId() == null || job.sceneId().isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "训练任务尚未生成场景资源");
        }
        GaussianSceneService.AssetContent asset = scenes.openAdminAsset(job.sceneId());
        GetObjectResponse response = asset.input();
        StreamingResponseBody body = output -> {
            try (InputStream input = response) {
                input.transferTo(output);
            }
        };
        ResponseEntity.BodyBuilder builder = ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(asset.contentType()))
                .cacheControl(CacheControl.noStore());
        if (asset.size() > 0) builder.contentLength(asset.size());
        return builder.body(body);
    }

    @DeleteMapping("/jobs/{id}")
    public ResponseEntity<Void> cleanup(
            @RequestHeader(value = TOKEN_HEADER, required = false) String token,
            @PathVariable String id) {
        authorize(token);
        GaussianSceneJobService.JobView job = jobs.get(id);
        if (job.sceneId() != null && !job.sceneId().isBlank()) scenes.delete(job.sceneId());
        return ResponseEntity.noContent().build();
    }

    private void authorize(String token) {
        String expected = properties.getBridgeToken();
        if (expected == null || expected.isBlank()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "本地训练桥未启用");
        }
        byte[] actualBytes = (token == null ? "" : token).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(actualBytes, expected.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "训练桥令牌无效");
        }
    }
}
