package com.harness.agent.gaussian;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harness.agent.config.GaussianSceneTrainingProperties;
import com.harness.agent.entity.GaussianSceneJobEntity;
import com.harness.agent.repository.GaussianSceneJobRepository;
import com.harness.agent.service.ArtifactStorageService;
import com.harness.agent.service.ArtifactStorageService.StoredObject;
import io.minio.GetObjectResponse;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.DoubleUnaryOperator;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/** 单视频自动生成 3DGS 的串行任务队列与 WSL/CUDA 训练编排。 */
@Service
public class GaussianSceneJobService {
    private static final long MAX_VIDEO_BYTES = 500L * 1024L * 1024L;
    private static final Set<String> VIDEO_EXTENSIONS = Set.of("mp4", "mov", "mkv", "webm", "m4v");
    private final GaussianSceneJobRepository jobs;
    private final GaussianSceneService scenes;
    private final ArtifactStorageService storage;
    private final GaussianSceneTrainingProperties properties;
    private final ObjectMapper objectMapper;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "gaussian-video-worker");
        thread.setDaemon(true);
        return thread;
    });
    private final ConcurrentHashMap<String, Process> activeProcesses = new ConcurrentHashMap<>();
    private final Set<String> cancelRequests = ConcurrentHashMap.newKeySet();
    private final HttpClient remoteHttp =
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();

    public GaussianSceneJobService(
            GaussianSceneJobRepository jobs,
            GaussianSceneService scenes,
            ArtifactStorageService storage,
            GaussianSceneTrainingProperties properties,
            ObjectMapper objectMapper) {
        this.jobs = jobs;
        this.scenes = scenes;
        this.storage = storage;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public record VideoJobInput(
            String name,
            String description,
            Long agentId,
            Long digitalHumanProfileId,
            String cameraConfig,
            Boolean enabled,
            Integer sortOrder) {}

    public record JobView(
            String id,
            String name,
            String description,
            String videoFileName,
            long videoSizeBytes,
            String status,
            String stage,
            int progress,
            String message,
            String errorMessage,
            String sceneId,
            Long agentId,
            Long digitalHumanProfileId,
            String createdBy,
            Instant createdAt,
            Instant startedAt,
            Instant finishedAt,
            Instant updatedAt) {}

    @PostConstruct
    void recoverJobs() {
        for (GaussianSceneJobEntity job : jobs.findAllByOrderByCreatedAtDesc()) {
            if (GaussianSceneJobEntity.STATUS_RUNNING.equals(job.getStatus())) {
                job.setStatus(GaussianSceneJobEntity.STATUS_FAILED);
                job.setStage("interrupted");
                job.setErrorMessage("后端服务重启，上一轮训练任务已中断，请重新提交");
                job.setMessage("任务被服务重启中断");
                job.setFinishedAt(Instant.now());
                job.setUpdatedAt(Instant.now());
                jobs.save(job);
            }
        }
        if (!properties.isEnabled()) return;
        for (GaussianSceneJobEntity queued : jobs.findByStatusOrderByCreatedAtAsc(
                GaussianSceneJobEntity.STATUS_QUEUED)) {
            executor.submit(() -> runJob(queued.getId()));
        }
    }

    @PreDestroy
    void shutdown() {
        activeProcesses.values().forEach(Process::destroyForcibly);
        executor.shutdownNow();
    }

    public JobView submit(VideoJobInput input, MultipartFile video, String operator) {
        if (!properties.isEnabled()) {
            throw new GaussianSceneException(HttpStatus.SERVICE_UNAVAILABLE, "本机 3DGS 训练服务未启用");
        }
        String name = required(input == null ? null : input.name(), "场景名称不能为空", 120);
        if (video == null || video.isEmpty()) {
            throw new GaussianSceneException(HttpStatus.BAD_REQUEST, "请选择用于生成 3D 空间的视频");
        }
        if (video.getSize() > MAX_VIDEO_BYTES) {
            throw new GaussianSceneException(HttpStatus.BAD_REQUEST, "生成视频不能超过 500 MB");
        }
        String fileName = safeFileName(video.getOriginalFilename());
        String extension = extensionOf(fileName);
        if (!VIDEO_EXTENSIONS.contains(extension)) {
            throw new GaussianSceneException(HttpStatus.BAD_REQUEST, "仅支持 MP4、MOV、MKV、WEBM、M4V 视频");
        }
        validateOptionalJson(input.cameraConfig());
        String id = UUID.randomUUID().toString();
        String actor = operator(operator);
        Path temp = null;
        StoredObject stored = null;
        try {
            temp = Files.createTempFile("harness-video-", "." + extension);
            video.transferTo(temp);
            stored = storage.storeGaussianScene(
                    id,
                    "input-" + UUID.randomUUID().toString().replace("-", ""),
                    fileName,
                    temp,
                    video.getContentType() == null ? "application/octet-stream" : video.getContentType());
            GaussianSceneJobEntity job = new GaussianSceneJobEntity();
            job.setId(id);
            job.setName(name);
            job.setDescription(optional(input.description(), 1000));
            job.setVideoObjectKey(stored.objectKey());
            job.setVideoFileName(fileName);
            job.setVideoContentType(stored.contentType());
            job.setVideoSizeBytes(stored.size());
            job.setStatus(GaussianSceneJobEntity.STATUS_QUEUED);
            job.setStage("queued");
            job.setProgress(0);
            job.setMessage("已上传视频，等待本机 GPU 训练");
            job.setAgentId(positive(input.agentId(), "绑定智能体标识不合法"));
            job.setDigitalHumanProfileId(
                    positive(input.digitalHumanProfileId(), "绑定数字人配置标识不合法"));
            job.setCameraConfig(trimOrNull(input.cameraConfig()));
            job.setEnabled(input.enabled() == null || input.enabled());
            job.setSortOrder(input.sortOrder() == null ? 0 : Math.max(0, Math.min(9999, input.sortOrder())));
            job.setCreatedBy(actor);
            Instant now = Instant.now();
            job.setCreatedAt(now);
            job.setUpdatedAt(now);
            JobView view = view(jobs.save(job));
            executor.submit(() -> runJob(id));
            return view;
        } catch (GaussianSceneException error) {
            if (stored != null) deleteObjectQuietly(stored.objectKey());
            throw error;
        } catch (IOException error) {
            if (stored != null) deleteObjectQuietly(stored.objectKey());
            throw new GaussianSceneException(HttpStatus.INTERNAL_SERVER_ERROR, "保存上传视频失败", error);
        } finally {
            if (temp != null) {
                try { Files.deleteIfExists(temp); } catch (IOException ignored) {}
            }
        }
    }

    public List<JobView> list() {
        return jobs.findAllByOrderByCreatedAtDesc().stream().map(this::view).toList();
    }

    public JobView get(String id) {
        return view(require(id));
    }

    public JobView cancel(String id) {
        GaussianSceneJobEntity job = require(id);
        if (GaussianSceneJobEntity.STATUS_SUCCEEDED.equals(job.getStatus())
                || GaussianSceneJobEntity.STATUS_FAILED.equals(job.getStatus())
                || GaussianSceneJobEntity.STATUS_CANCELED.equals(job.getStatus())) {
            return view(job);
        }
        cancelRequests.add(id);
        Process process = activeProcesses.get(id);
        if (process != null) process.destroyForcibly();
        if (GaussianSceneJobEntity.STATUS_QUEUED.equals(job.getStatus())) {
            finish(job, GaussianSceneJobEntity.STATUS_CANCELED, "canceled", "任务已取消", null);
        }
        return get(id);
    }

    private void runJob(String id) {
        GaussianSceneJobEntity job = jobs.findById(id).orElse(null);
        if (job == null || GaussianSceneJobEntity.STATUS_CANCELED.equals(job.getStatus())) return;
        if (cancelRequests.remove(id)) {
            finish(job, GaussianSceneJobEntity.STATUS_CANCELED, "canceled", "任务已取消", null);
            return;
        }
        job.setStatus(GaussianSceneJobEntity.STATUS_RUNNING);
        job.setStage("prepare");
        job.setProgress(1);
        job.setMessage("正在准备视频与 COLMAP 位姿重建");
        job.setStartedAt(Instant.now());
        job.setUpdatedAt(Instant.now());
        jobs.save(job);

        Path jobDir = workspaceRoot().resolve(id).normalize();
        boolean paused = false;
        StoredObject generated = null;
        try {
            if (properties.hasRemoteTraining()) {
                runRemoteJob(job);
                return;
            }
            Files.createDirectories(jobDir);
            Path inputVideo = jobDir.resolve("input." + extensionOf(job.getVideoFileName()));
            downloadVideo(job.getVideoObjectKey(), inputVideo);
            String wslJobDir = wslPath(jobDir);
            List<String> prepareArgs = new ArrayList<>(List.of(
                    properties.getPython(),
                    properties.getPrepareScript(),
                    "prepare",
                    "--video",
                    wslPath(inputVideo),
                    "--workspace",
                    wslJobDir,
                    "--max-frames",
                    String.valueOf(properties.getMaxFrames()),
                    "--max-width",
                    String.valueOf(properties.getMaxWidth())));
            prepareArgs.add("--min-registered-ratio");
            prepareArgs.add(String.valueOf(properties.getMinRegisteredRatio()));
            if (properties.getCameraParams() != null && !properties.getCameraParams().isBlank()) {
                prepareArgs.add("--camera-params");
                prepareArgs.add(properties.getCameraParams().trim());
            }
            RunResult prepared = runPipeline(
                    id,
                    job,
                    prepareArgs,
                    raw -> 5.0 + raw * 0.50);
            if (prepared.canceled()) {
                finish(job, GaussianSceneJobEntity.STATUS_CANCELED, "canceled", "任务已取消", null);
                return;
            }
            if (!prepared.success()) throw new IllegalStateException(prepared.error());

            if (properties.isExclusiveGpu()) {
                paused = true;
                update(job, "gpu", 55, "正在暂停实时数字人与语音识别，释放 GPU 显存");
                pauseRealtimeServices();
            }
            Path output = jobDir.resolve("scene.splat");
            RunResult trained = runPipeline(
                    id,
                    job,
                    List.of(
                            properties.getPython(),
                            properties.getTrainScript(),
                            "--dataset",
                            wslPath(jobDir.resolve("dataset")),
                            "--output",
                            wslPath(output),
                            "--steps",
                            String.valueOf(properties.getMaxSteps()),
                            "--max-points",
                            String.valueOf(properties.getMaxPoints()),
                            "--max-splats",
                            String.valueOf(properties.getMaxSplats()),
                            "--log-every",
                            "25"),
                    raw -> 55.0 + raw * 0.40);
            if (trained.canceled()) {
                finish(job, GaussianSceneJobEntity.STATUS_CANCELED, "canceled", "任务已取消", null);
                return;
            }
            if (!trained.success()) throw new IllegalStateException(trained.error());
            if (!Files.isRegularFile(output) || Files.size(output) == 0) {
                throw new IllegalStateException("训练完成但未生成 SPLAT 文件");
            }

            update(job, "publish", 97, "正在保存生成的 3DGS 场景");
            String sceneId = UUID.randomUUID().toString();
            generated = storage.storeGaussianScene(
                    sceneId,
                    "generated-" + UUID.randomUUID().toString().replace("-", ""),
                    "scene.splat",
                    output,
                    "application/octet-stream");
            GaussianSceneService.SceneView scene = scenes.createGenerated(
                    sceneId,
                    new GaussianSceneService.SceneInput(
                            job.getName(),
                            job.getDescription(),
                            job.getAgentId(),
                            job.getDigitalHumanProfileId(),
                            job.getCameraConfig(),
                            job.getEnabled(),
                            job.getSortOrder()),
                    generated,
                    "scene.splat",
                    "SPLAT",
                    Files.size(output),
                    job.getCreatedBy());
            job.setSceneId(scene.id());
            finish(job, GaussianSceneJobEntity.STATUS_SUCCEEDED, "done", "3D 场景生成完成，可在场景列表中预览和发布", null);
        } catch (Exception error) {
            if (cancelRequests.contains(id)) {
                finish(job, GaussianSceneJobEntity.STATUS_CANCELED, "canceled", "任务已取消", null);
            } else {
                finish(
                        job,
                        GaussianSceneJobEntity.STATUS_FAILED,
                        "failed",
                        "视频生成 3D 空间失败",
                        error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage());
            }
            if (generated != null && job.getSceneId() == null) deleteObjectQuietly(generated.objectKey());
        } finally {
            activeProcesses.remove(id);
            cancelRequests.remove(id);
            if (paused) resumeRealtimeServices(job);
            deleteWorkspace(jobDir);
        }
    }

    /** 线上后端模式：把视频交给花生壳映射后的本机训练桥，并将 SPLAT 回传到线上 MinIO。 */
    private void runRemoteJob(GaussianSceneJobEntity job) throws IOException, InterruptedException {
        String baseUrl = properties.getRemoteUrl().trim();
        while (baseUrl.endsWith("/")) baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        String token = properties.getRemoteToken() == null ? "" : properties.getRemoteToken().trim();
        if (token.isEmpty()) throw new IllegalStateException("未配置本地 3DGS 训练桥令牌");
        Path tempDir = workspaceRoot().resolve("remote-" + job.getId()).normalize();
        Files.createDirectories(tempDir);
        String remoteJobId = null;
        try {
            Path input = tempDir.resolve("input." + extensionOf(job.getVideoFileName()));
            downloadVideo(job.getVideoObjectKey(), input);
            update(job, "upload", 2, "正在把视频发送到本地 GPU 训练节点");
            JsonNode submitted = submitRemoteJob(baseUrl, token, job, input);
            remoteJobId = submitted.path("id").asText("");
            if (remoteJobId.isBlank()) throw new IllegalStateException("本地训练桥没有返回任务标识");

            long deadline = System.nanoTime() + Duration.ofHours(6).toNanos();
            JsonNode remote;
            while (true) {
                if (cancelRequests.contains(job.getId())) {
                    cancelRemoteJob(baseUrl, token, remoteJobId);
                    finish(job, GaussianSceneJobEntity.STATUS_CANCELED, "canceled", "任务已取消", null);
                    return;
                }
                if (System.nanoTime() > deadline) throw new IllegalStateException("本地 3DGS 训练任务超时");
                remote = remoteJson(baseUrl + "/jobs/" + remoteJobId, token, 30);
                String status = remote.path("status").asText("running");
                int progress = Math.max(0, Math.min(96, remote.path("progress").asInt(job.getProgress())));
                job.setProgress(Math.max(job.getProgress() == null ? 0 : job.getProgress(), progress));
                job.setStage(remote.path("stage").asText(job.getStage()));
                job.setMessage(remote.path("message").asText(job.getMessage()));
                job.setUpdatedAt(Instant.now());
                jobs.save(job);
                if (GaussianSceneJobEntity.STATUS_SUCCEEDED.equals(status)) break;
                if (GaussianSceneJobEntity.STATUS_FAILED.equals(status)) {
                    String detail = remote.path("errorMessage").asText(remote.path("message").asText("本地 3DGS 训练失败"));
                    throw new IllegalStateException(detail);
                }
                if (GaussianSceneJobEntity.STATUS_CANCELED.equals(status)) {
                    finish(job, GaussianSceneJobEntity.STATUS_CANCELED, "canceled", "任务已取消", null);
                    return;
                }
                Thread.sleep(1000);
            }

            update(job, "download", 97, "正在从本地训练节点回传 3DGS 资源");
            Path output = tempDir.resolve("scene.splat");
            downloadRemoteAsset(baseUrl, token, remoteJobId, output);
            if (!Files.isRegularFile(output) || Files.size(output) == 0) {
                throw new IllegalStateException("本地训练完成但回传的 SPLAT 文件为空");
            }
            update(job, "publish", 99, "正在保存生成的 3DGS 场景");
            String sceneId = UUID.randomUUID().toString();
            StoredObject stored = null;
            try {
                stored = storage.storeGaussianScene(
                        sceneId,
                        "generated-" + UUID.randomUUID().toString().replace("-", ""),
                        "scene.splat",
                        output,
                        "application/octet-stream");
                GaussianSceneService.SceneView scene = scenes.createGenerated(
                        sceneId,
                        new GaussianSceneService.SceneInput(
                                job.getName(),
                                job.getDescription(),
                                job.getAgentId(),
                                job.getDigitalHumanProfileId(),
                                job.getCameraConfig(),
                                job.getEnabled(),
                                job.getSortOrder()),
                        stored,
                        "scene.splat",
                        "SPLAT",
                        Files.size(output),
                        job.getCreatedBy());
                job.setSceneId(scene.id());
            } catch (RuntimeException | IOException error) {
                if (stored != null) deleteObjectQuietly(stored.objectKey());
                throw error;
            }
            finish(job, GaussianSceneJobEntity.STATUS_SUCCEEDED, "done", "3D 场景生成完成，可在场景列表中预览和发布", null);
        } finally {
            if (remoteJobId != null && !remoteJobId.isBlank()) cleanupRemoteJob(baseUrl, token, remoteJobId);
            deleteWorkspace(tempDir);
        }
    }

    private JsonNode submitRemoteJob(
            String baseUrl, String token, GaussianSceneJobEntity job, Path video) throws IOException, InterruptedException {
        String boundary = "----Harness3dgs" + UUID.randomUUID().toString().replace("-", "");
        ByteArrayOutputStream prefix = new ByteArrayOutputStream();
        writeField(prefix, boundary, "name", job.getName());
        writeField(prefix, boundary, "description", job.getDescription() == null ? "" : job.getDescription());
        writeFileHeader(
                prefix,
                boundary,
                "video",
                job.getVideoFileName(),
                job.getVideoContentType() == null ? "application/octet-stream" : job.getVideoContentType());
        Path multipart = video.resolveSibling("request.multipart");
        try (var output = Files.newOutputStream(multipart)) {
            prefix.writeTo(output);
            Files.copy(video, output);
            output.write("\r\n".getBytes(StandardCharsets.UTF_8));
            output.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/jobs"))
                .timeout(Duration.ofMinutes(10))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .header("X-Harness-Bridge-Token", token)
                .POST(HttpRequest.BodyPublishers.ofFile(multipart))
                .build();
        return parseRemoteJson(remoteHttp.send(request, HttpResponse.BodyHandlers.ofString()));
    }

    private JsonNode remoteJson(String url, String token, int timeoutSeconds) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("X-Harness-Bridge-Token", token)
                .GET()
                .build();
        return parseRemoteJson(remoteHttp.send(request, HttpResponse.BodyHandlers.ofString()));
    }

    private JsonNode parseRemoteJson(HttpResponse<String> response) throws IOException {
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("本地 3DGS 训练桥返回 HTTP " + response.statusCode() + ": " + tail(response.body(), 500));
        }
        JsonNode root = objectMapper.readTree(response.body());
        if (root == null || !root.isObject()) throw new IllegalStateException("本地 3DGS 训练桥返回无效 JSON");
        return root;
    }

    private void downloadRemoteAsset(String baseUrl, String token, String remoteJobId, Path target)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/jobs/" + remoteJobId + "/asset"))
                .timeout(Duration.ofMinutes(10))
                .header("X-Harness-Bridge-Token", token)
                .GET()
                .build();
        HttpResponse<InputStream> response = remoteHttp.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            String detail;
            try (InputStream error = response.body()) {
                detail = new String(error.readAllBytes(), StandardCharsets.UTF_8);
            }
            throw new IllegalStateException("下载本地 3DGS 资源失败（HTTP " + response.statusCode() + "）: " + tail(detail, 500));
        }
        try (InputStream input = response.body()) {
            Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void cancelRemoteJob(String baseUrl, String token, String remoteJobId) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/jobs/" + remoteJobId + "/cancel"))
                    .timeout(Duration.ofSeconds(30))
                    .header("X-Harness-Bridge-Token", token)
                    .POST(HttpRequest.BodyPublishers.noBody())
                    .build();
            remoteHttp.send(request, HttpResponse.BodyHandlers.discarding());
        } catch (Exception ignored) {
            // 取消失败不覆盖本地任务状态。
        }
    }

    private void cleanupRemoteJob(String baseUrl, String token, String remoteJobId) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/jobs/" + remoteJobId))
                    .timeout(Duration.ofSeconds(30))
                    .header("X-Harness-Bridge-Token", token)
                    .DELETE()
                    .build();
            remoteHttp.send(request, HttpResponse.BodyHandlers.discarding());
        } catch (Exception ignored) {
            // 本地草稿清理失败不影响线上已生成场景。
        }
    }

    private static void writeField(ByteArrayOutputStream out, String boundary, String name, String value)
            throws IOException {
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
        out.write((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
        out.write("\r\n".getBytes(StandardCharsets.UTF_8));
    }

    private static void writeFileHeader(
            ByteArrayOutputStream out, String boundary, String name, String filename, String contentType)
            throws IOException {
        String safeName = filename == null ? "input.mp4" : filename.replaceAll("[\r\n\"/\\\\]", "_");
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name
                        + "\"; filename=\"" + safeName + "\"\r\nContent-Type: " + contentType + "\r\n\r\n")
                .getBytes(StandardCharsets.UTF_8));
    }

    private record RunResult(boolean success, boolean canceled, String error) {}

    private RunResult runPipeline(
            String jobId,
            GaussianSceneJobEntity job,
            List<String> pythonArgs,
            DoubleUnaryOperator progressMapper) throws IOException, InterruptedException {
        List<String> command = new ArrayList<>();
        command.add("wsl.exe");
        command.add("-d");
        command.add(properties.getDistro());
        command.add("--");
        command.add("env");
        command.add("CUDA_HOME=/opt/cuda");
        command.add("PATH=/opt/cuda/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin");
        command.add("MAX_JOBS=4");
        command.add("TORCH_CUDA_ARCH_LIST=8.9");
        command.add("PYTHONUNBUFFERED=1");
        command.add("PYTHONIOENCODING=utf-8");
        command.addAll(pythonArgs);
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.redirectErrorStream(true);
        Process process = builder.start();
        activeProcesses.put(jobId, process);
        StringBuilder tail = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (cancelRequests.contains(jobId)) {
                    process.destroyForcibly();
                    break;
                }
                if (line.startsWith("PROGRESS:")) {
                    handleProgress(job, line.substring("PROGRESS:".length()), progressMapper);
                } else if (!line.isBlank()) {
                    tail.append(line).append('\n');
                    if (tail.length() > 8000) tail.delete(0, tail.length() - 8000);
                }
            }
        } finally {
            activeProcesses.remove(jobId, process);
        }
        int exit = process.waitFor();
        if (cancelRequests.contains(jobId)) return new RunResult(false, true, "已取消");
        if (exit == 0) return new RunResult(true, false, null);
        String detail = tail.toString().trim();
        int progressMarker = detail.lastIndexOf("PIPELINE_ERROR:");
        if (progressMarker >= 0) detail = detail.substring(progressMarker + "PIPELINE_ERROR:".length()).trim();
        if (detail.length() > 1800) detail = detail.substring(detail.length() - 1800);
        return new RunResult(false, false, detail.isBlank() ? "训练进程异常退出（exit=" + exit + "）" : detail);
    }

    private void handleProgress(
            GaussianSceneJobEntity job, String json, DoubleUnaryOperator mapper) {
        try {
            JsonNode node = objectMapper.readTree(json);
            double raw = node.path("percent").asDouble(0);
            int percent = (int) Math.round(Math.max(0, Math.min(100, mapper.applyAsDouble(raw))));
            job.setProgress(Math.max(job.getProgress() == null ? 0 : job.getProgress(), percent));
            job.setStage(node.path("stage").asText(job.getStage()));
            job.setMessage(node.path("message").asText(job.getMessage()));
            job.setUpdatedAt(Instant.now());
            jobs.save(job);
        } catch (Exception ignored) {
            // 单条进度解析失败不终止训练。
        }
    }

    private void pauseRealtimeServices() {
        runPowerShell(properties.getFunAsrStopScript(), 60);
        runPowerShell(properties.getOpenTalkingStopScript(), 60);
    }

    private void resumeRealtimeServices(GaussianSceneJobEntity job) {
        try {
            runPowerShell(properties.getOpenTalkingStartScript(), 90);
            runPowerShell(properties.getFunAsrStartScript(), 120);
        } catch (Exception error) {
            job.setMessage((job.getMessage() == null ? "" : job.getMessage())
                    + "；实时服务自动恢复失败，请运行本地启动脚本");
            job.setUpdatedAt(Instant.now());
            jobs.save(job);
        }
    }

    private void runPowerShell(String script, long timeoutSeconds) {
        if (script == null || script.isBlank() || !Files.isRegularFile(Path.of(script))) {
            throw new IllegalStateException("GPU 协调脚本不存在：" + script);
        }
        try {
            Process process = new ProcessBuilder(
                    "powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script)
                    .redirectErrorStream(true)
                    .start();
            boolean finished = process.waitFor(timeoutSeconds, java.util.concurrent.TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new IllegalStateException("GPU 协调脚本执行超时：" + script);
            }
            if (process.exitValue() != 0) {
                String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                throw new IllegalStateException("GPU 协调脚本执行失败：" + tail(output, 500));
            }
        } catch (IOException error) {
            throw new IllegalStateException("GPU 协调脚本启动失败：" + script, error);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("GPU 协调脚本被中断", error);
        }
    }

    private void downloadVideo(String objectKey, Path target) throws IOException {
        try (GetObjectResponse input = storage.open(objectKey)) {
            Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void update(GaussianSceneJobEntity job, String stage, int progress, String message) {
        job.setStage(stage);
        job.setProgress(progress);
        job.setMessage(message);
        job.setUpdatedAt(Instant.now());
        jobs.save(job);
    }

    private void finish(
            GaussianSceneJobEntity job,
            String status,
            String stage,
            String message,
            String error) {
        job.setStatus(status);
        job.setStage(stage);
        job.setMessage(message);
        job.setErrorMessage(error == null ? null : truncate(error, 3900));
        if (GaussianSceneJobEntity.STATUS_SUCCEEDED.equals(status)) job.setProgress(100);
        job.setFinishedAt(Instant.now());
        job.setUpdatedAt(Instant.now());
        jobs.save(job);
    }

    private GaussianSceneJobEntity require(String id) {
        return jobs.findById(id)
                .orElseThrow(() -> new GaussianSceneException(HttpStatus.NOT_FOUND, "3DGS 生成任务不存在"));
    }

    private JobView view(GaussianSceneJobEntity job) {
        return new JobView(
                job.getId(),
                job.getName(),
                job.getDescription(),
                job.getVideoFileName(),
                job.getVideoSizeBytes(),
                job.getStatus(),
                job.getStage(),
                job.getProgress() == null ? 0 : job.getProgress(),
                job.getMessage(),
                job.getErrorMessage(),
                job.getSceneId(),
                job.getAgentId(),
                job.getDigitalHumanProfileId(),
                job.getCreatedBy(),
                job.getCreatedAt(),
                job.getStartedAt(),
                job.getFinishedAt(),
                job.getUpdatedAt());
    }

    private Path workspaceRoot() {
        Path path = Path.of(properties.getWorkspaceDir());
        if (!path.isAbsolute()) path = Path.of("").toAbsolutePath().resolve(path);
        return path.toAbsolutePath().normalize();
    }

    private String wslPath(Path path) {
        String normalized = path.toAbsolutePath().normalize().toString().replace('\\', '/');
        if (normalized.length() >= 3 && normalized.charAt(1) == ':') {
            return "/mnt/" + Character.toLowerCase(normalized.charAt(0)) + normalized.substring(2);
        }
        return normalized;
    }

    private void deleteWorkspace(Path directory) {
        Path root = workspaceRoot();
        Path target = directory.toAbsolutePath().normalize();
        if (!target.startsWith(root) || target.equals(root) || !Files.exists(target)) return;
        try (Stream<Path> walk = Files.walk(target)) {
            walk.sorted((left, right) -> right.compareTo(left)).forEach(path -> {
                try { Files.deleteIfExists(path); } catch (IOException ignored) {}
            });
        } catch (IOException ignored) {}
    }

    private void deleteObjectQuietly(String objectKey) {
        try { storage.delete(objectKey); } catch (RuntimeException ignored) {}
    }

    private void validateOptionalJson(String value) {
        String raw = trimOrNull(value);
        if (raw == null) return;
        try {
            JsonNode node = objectMapper.readTree(raw);
            if (node == null || !node.isObject()) throw new IllegalArgumentException();
        } catch (Exception error) {
            throw new GaussianSceneException(HttpStatus.BAD_REQUEST, "相机配置不是有效的 JSON 对象");
        }
    }

    private Long positive(Long value, String message) {
        if (value == null) return null;
        if (value <= 0) throw new GaussianSceneException(HttpStatus.BAD_REQUEST, message);
        return value;
    }

    private String required(String value, String message, int maxLength) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) throw new GaussianSceneException(HttpStatus.BAD_REQUEST, message);
        if (text.length() > maxLength) throw new GaussianSceneException(HttpStatus.BAD_REQUEST, message + "过长");
        return text;
    }

    private String optional(String value, int maxLength) {
        String text = trimOrNull(value);
        if (text != null && text.length() > maxLength) {
            throw new GaussianSceneException(HttpStatus.BAD_REQUEST, "描述不能超过 " + maxLength + " 个字符");
        }
        return text;
    }

    private String trimOrNull(String value) {
        String text = value == null ? "" : value.trim();
        return text.isEmpty() ? null : text;
    }

    private String operator(String value) {
        String text = trimOrNull(value);
        return text == null ? "system" : text;
    }

    private String safeFileName(String original) {
        String raw = original == null ? "" : original.replace('\\', '/');
        int separator = raw.lastIndexOf('/');
        String value = (separator >= 0 ? raw.substring(separator + 1) : raw)
                .replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_")
                .trim();
        if (value.isBlank() || ".".equals(value) || "..".equals(value)) value = "input.mp4";
        return value.length() > 180 ? value.substring(0, 180) : value;
    }

    private String extensionOf(String fileName) {
        int dot = fileName == null ? -1 : fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private String tail(String value, int maxLength) {
        if (value == null) return "";
        return value.length() <= maxLength ? value : value.substring(value.length() - maxLength);
    }

    private String truncate(String value, int maxLength) {
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}
