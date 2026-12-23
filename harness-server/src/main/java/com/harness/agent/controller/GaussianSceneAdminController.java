package com.harness.agent.controller;

import com.harness.agent.gaussian.GaussianSceneService;
import com.harness.agent.gaussian.GaussianSceneJobService;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/** 运维管理中的 3DGS 场景上传、编辑、替换资源与发布接口。 */
@RestController
@RequestMapping("/api/system/gaussian-scenes")
public class GaussianSceneAdminController {

    private final GaussianSceneService scenes;
    private final GaussianSceneJobService jobs;

    public GaussianSceneAdminController(
            GaussianSceneService scenes, GaussianSceneJobService jobs) {
        this.scenes = scenes;
        this.jobs = jobs;
    }

    public record PublishInput(Boolean published) {}

    @GetMapping
    @PreAuthorize("@ss.hasPermi('system:gaussian-scene:list')")
    public List<GaussianSceneService.SceneView> list(
            @RequestParam(required = false) String keyword) {
        return scenes.listAdmin(keyword);
    }

    @GetMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('system:gaussian-scene:list')")
    public GaussianSceneService.SceneView get(@PathVariable String id) {
        return scenes.getAdmin(id);
    }

    @GetMapping("/jobs")
    @PreAuthorize("@ss.hasPermi('system:gaussian-scene:video:generate')")
    public List<GaussianSceneJobService.JobView> jobs() {
        return jobs.list();
    }

    @GetMapping("/jobs/{id}")
    @PreAuthorize("@ss.hasPermi('system:gaussian-scene:video:generate')")
    public GaussianSceneJobService.JobView job(@PathVariable String id) {
        return jobs.get(id);
    }

    @PostMapping(value = "/jobs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@ss.hasPermi('system:gaussian-scene:video:generate')")
    public GaussianSceneJobService.JobView generateFromVideo(
            @RequestPart("video") MultipartFile video,
            @RequestParam("name") String name,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) Long agentId,
            @RequestParam(required = false) Long digitalHumanProfileId,
            @RequestParam(required = false) String cameraConfig,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false) Integer sortOrder,
            Authentication authentication) {
        return jobs.submit(
                new GaussianSceneJobService.VideoJobInput(
                        name,
                        description,
                        agentId,
                        digitalHumanProfileId,
                        cameraConfig,
                        enabled,
                        sortOrder),
                video,
                currentUsername(authentication));
    }

    @PostMapping("/jobs/{id}/cancel")
    @PreAuthorize("@ss.hasPermi('system:gaussian-scene:video:generate')")
    public GaussianSceneJobService.JobView cancelJob(@PathVariable String id) {
        return jobs.cancel(id);
    }

    @GetMapping("/{id}/asset")
    @PreAuthorize("@ss.hasPermi('system:gaussian-scene:list')")
    public ResponseEntity<StreamingResponseBody> asset(@PathVariable String id) {
        return GaussianSceneController.stream(scenes.openAdminAsset(id));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@ss.hasPermi('system:gaussian-scene:add') and @ss.hasPermi('system:gaussian-scene:asset:upload')")
    public GaussianSceneService.SceneView create(
            @RequestPart("file") MultipartFile file,
            @RequestParam("name") String name,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) Long agentId,
            @RequestParam(required = false) Long digitalHumanProfileId,
            @RequestParam(required = false) String cameraConfig,
            @RequestParam(required = false) Boolean enabled,
            @RequestParam(required = false) Integer sortOrder,
            Authentication authentication) {
        GaussianSceneService.SceneInput input =
                new GaussianSceneService.SceneInput(
                        name,
                        description,
                        agentId,
                        digitalHumanProfileId,
                        cameraConfig,
                        enabled,
                        sortOrder);
        return scenes.create(input, file, currentUsername(authentication));
    }

    @PutMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('system:gaussian-scene:edit')")
    public GaussianSceneService.SceneView update(
            @PathVariable String id,
            @RequestBody(required = false) GaussianSceneService.SceneInput input,
            Authentication authentication) {
        return scenes.update(id, input, currentUsername(authentication));
    }

    @PutMapping(value = "/{id}/asset", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@ss.hasPermi('system:gaussian-scene:edit') and @ss.hasPermi('system:gaussian-scene:asset:upload')")
    public GaussianSceneService.SceneView replaceAsset(
            @PathVariable String id,
            @RequestPart("file") MultipartFile file,
            Authentication authentication) {
        return scenes.replaceAsset(id, file, currentUsername(authentication));
    }

    @PutMapping("/{id}/publish")
    @PreAuthorize("@ss.hasPermi('system:gaussian-scene:publish')")
    public GaussianSceneService.SceneView publish(
            @PathVariable String id,
            @RequestBody(required = false) PublishInput input,
            Authentication authentication) {
        if (input == null || input.published() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请指定发布状态");
        }
        return scenes.setPublished(id, input.published(), currentUsername(authentication));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@ss.hasPermi('system:gaussian-scene:remove')")
    public ResponseEntity<Void> delete(@PathVariable String id) {
        scenes.delete(id);
        return ResponseEntity.noContent().build();
    }

    private static String currentUsername(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "用户未登录");
        }
        return authentication.getName();
    }
}
