package com.harness.agent.gaussian;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.harness.agent.entity.GaussianSceneEntity;
import com.harness.agent.repository.GaussianSceneRepository;
import com.harness.agent.service.ArtifactStorageService;
import com.harness.agent.service.ArtifactStorageService.StoredObject;
import io.minio.GetObjectResponse;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** 3D 高斯泼溅场景的元数据、MinIO 资源与发布状态管理。 */
@Service
public class GaussianSceneService {

    private static final long MAX_ASSET_BYTES = 300L * 1024L * 1024L;
    private static final Map<String, String> FORMATS =
            Map.of(
                    "ply", "PLY",
                    "spz", "SPZ",
                    "splat", "SPLAT",
                    "ksplat", "KSPLAT");

    private final GaussianSceneRepository scenes;
    private final ArtifactStorageService storage;
    private final ObjectMapper objectMapper;

    public GaussianSceneService(
            GaussianSceneRepository scenes,
            ArtifactStorageService storage,
            ObjectMapper objectMapper) {
        this.scenes = scenes;
        this.storage = storage;
        this.objectMapper = objectMapper;
    }

    public record SceneInput(
            String name,
            String description,
            Long agentId,
            Long digitalHumanProfileId,
            String cameraConfig,
            Boolean enabled,
            Integer sortOrder) {}

    public record SceneView(
            String id,
            String name,
            String description,
            String assetFileName,
            String assetFormat,
            String assetContentType,
            long assetSizeBytes,
            String assetSha256,
            String status,
            Boolean enabled,
            Long agentId,
            Long digitalHumanProfileId,
            String cameraConfig,
            Integer sortOrder,
            String createdBy,
            String updatedBy,
            Instant createdAt,
            Instant updatedAt) {}

    private record PreparedAsset(Path path, String fileName, String format, long size) {}

    public List<SceneView> listAdmin(String keyword) {
        return filter(scenes.findAllByOrderBySortOrderAscUpdatedAtDesc(), keyword).stream()
                .map(this::view)
                .toList();
    }

    public List<SceneView> listPublished(String keyword) {
        return filter(
                        scenes.findByStatusAndEnabledTrueOrderBySortOrderAscUpdatedAtDesc(
                                GaussianSceneEntity.STATUS_PUBLISHED),
                        keyword)
                .stream()
                .map(this::view)
                .toList();
    }

    public SceneView getAdmin(String id) {
        return view(requireAny(id));
    }

    public SceneView getPublished(String id) {
        return view(requirePublished(id));
    }

    @Transactional
    public SceneView create(SceneInput input, MultipartFile file, String operator) {
        PreparedAsset prepared = prepareAsset(file);
        String id = UUID.randomUUID().toString();
        GaussianSceneEntity entity = new GaussianSceneEntity();
        entity.setId(id);
        applyMetadata(entity, input);
        String actor = operator(operator);
        entity.setCreatedBy(actor);
        entity.setUpdatedBy(actor);
        Instant now = Instant.now();
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        StoredObject stored = null;
        try {
            stored = storeAsset(id, prepared);
            applyAsset(entity, prepared, stored);
            entity.setStatus(GaussianSceneEntity.STATUS_DRAFT);
            return view(scenes.save(entity));
        } catch (GaussianSceneException error) {
            deleteObjectQuietly(stored);
            throw error;
        } catch (RuntimeException error) {
            deleteObjectQuietly(stored);
            throw new GaussianSceneException(HttpStatus.INTERNAL_SERVER_ERROR, "保存场景失败", error);
        } finally {
            deleteFileQuietly(prepared.path());
        }
    }

    /** 保存由视频生成流水线已经写入 MinIO 的 SPLAT 场景。 */
    @Transactional
    public SceneView createGenerated(
            String sceneId,
            SceneInput input,
            StoredObject stored,
            String fileName,
            String format,
            long size,
            String operator) {
        if (sceneId == null || sceneId.isBlank() || stored == null || stored.objectKey() == null) {
            throw new GaussianSceneException(HttpStatus.BAD_REQUEST, "生成的场景资源不完整");
        }
        GaussianSceneEntity entity = new GaussianSceneEntity();
        entity.setId(sceneId.trim());
        applyMetadata(entity, input);
        String actor = operator(operator);
        entity.setCreatedBy(actor);
        entity.setUpdatedBy(actor);
        Instant now = Instant.now();
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        entity.setObjectKey(stored.objectKey());
        entity.setAssetFileName(fileName);
        entity.setAssetFormat(format);
        entity.setAssetContentType(stored.contentType());
        entity.setAssetSizeBytes(size);
        entity.setAssetSha256(stored.sha256());
        entity.setStatus(GaussianSceneEntity.STATUS_DRAFT);
        return view(scenes.save(entity));
    }

    @Transactional
    public SceneView update(String id, SceneInput input, String operator) {
        GaussianSceneEntity entity = requireAny(id);
        applyMetadata(entity, input);
        entity.setUpdatedBy(operator(operator));
        entity.setUpdatedAt(Instant.now());
        return view(scenes.save(entity));
    }

    @Transactional
    public SceneView replaceAsset(String id, MultipartFile file, String operator) {
        GaussianSceneEntity entity = requireAny(id);
        PreparedAsset prepared = prepareAsset(file);
        String oldObjectKey = entity.getObjectKey();
        StoredObject stored = null;
        try {
            stored = storeAsset(id, prepared);
            applyAsset(entity, prepared, stored);
            entity.setUpdatedBy(operator(operator));
            entity.setUpdatedAt(Instant.now());
            SceneView saved = view(scenes.save(entity));
            try {
                storage.delete(oldObjectKey);
            } catch (RuntimeException ignored) {
                // 数据库已指向新资源；旧对象清理失败不阻断本次替换。
            }
            return saved;
        } catch (GaussianSceneException error) {
            deleteObjectQuietly(stored);
            throw error;
        } catch (RuntimeException error) {
            deleteObjectQuietly(stored);
            throw new GaussianSceneException(HttpStatus.INTERNAL_SERVER_ERROR, "替换场景资源失败", error);
        } finally {
            deleteFileQuietly(prepared.path());
        }
    }

    @Transactional
    public SceneView setPublished(String id, boolean published, String operator) {
        GaussianSceneEntity entity = requireAny(id);
        entity.setStatus(
                published
                        ? GaussianSceneEntity.STATUS_PUBLISHED
                        : GaussianSceneEntity.STATUS_DRAFT);
        entity.setEnabled(true);
        entity.setUpdatedBy(operator(operator));
        entity.setUpdatedAt(Instant.now());
        return view(scenes.save(entity));
    }

    @Transactional
    public void delete(String id) {
        GaussianSceneEntity entity = requireAny(id);
        String objectKey = entity.getObjectKey();
        scenes.delete(entity);
        try {
            storage.delete(objectKey);
        } catch (RuntimeException ignored) {
            // 数据库记录已删除，残留对象可由后台清理任务回收。
        }
    }

    public AssetContent openPublishedAsset(String id) {
        return open(requirePublished(id));
    }

    public AssetContent openAdminAsset(String id) {
        return open(requireAny(id));
    }

    private AssetContent open(GaussianSceneEntity entity) {
        try {
            GetObjectResponse input = storage.open(entity.getObjectKey());
            return new AssetContent(
                    input,
                    entity.getAssetSizeBytes(),
                    entity.getAssetContentType(),
                    entity.getAssetFileName());
        } catch (RuntimeException error) {
            throw new GaussianSceneException(
                    HttpStatus.SERVICE_UNAVAILABLE, "读取 3D 场景资源失败", error);
        }
    }

    public record AssetContent(
            GetObjectResponse input, long size, String contentType, String fileName) {}

    private GaussianSceneEntity requireAny(String id) {
        String safeId = id == null ? "" : id.trim();
        return scenes
                .findById(safeId)
                .orElseThrow(
                        () ->
                                new GaussianSceneException(
                                        HttpStatus.NOT_FOUND, "3D 场景不存在"));
    }

    private GaussianSceneEntity requirePublished(String id) {
        GaussianSceneEntity entity = requireAny(id);
        if (!Boolean.TRUE.equals(entity.getEnabled())
                || !GaussianSceneEntity.STATUS_PUBLISHED.equals(entity.getStatus())) {
            throw new GaussianSceneException(HttpStatus.NOT_FOUND, "3D 场景不存在或尚未发布");
        }
        return entity;
    }

    private List<GaussianSceneEntity> filter(List<GaussianSceneEntity> source, String keyword) {
        String query = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return source;
        return source.stream()
                .filter(
                        item ->
                                contains(item.getName(), query)
                                        || contains(item.getDescription(), query)
                                        || contains(item.getAssetFormat(), query)
                                        || contains(item.getCreatedBy(), query))
                .toList();
    }

    private boolean contains(String value, String query) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(query);
    }

    private void applyMetadata(GaussianSceneEntity entity, SceneInput input) {
        if (input == null) {
            throw new GaussianSceneException(HttpStatus.BAD_REQUEST, "场景配置不能为空");
        }
        entity.setName(required(input.name(), "场景名称不能为空", 120));
        entity.setDescription(optional(input.description(), 1000));
        entity.setAgentId(optionalPositive(input.agentId(), "绑定智能体标识不合法"));
        entity.setDigitalHumanProfileId(
                optionalPositive(input.digitalHumanProfileId(), "绑定数字人配置标识不合法"));
        entity.setCameraConfig(normalizeCameraConfig(input.cameraConfig()));
        entity.setEnabled(input.enabled() == null || input.enabled());
        entity.setSortOrder(
                input.sortOrder() == null ? 0 : Math.max(0, Math.min(9999, input.sortOrder())));
    }

    private PreparedAsset prepareAsset(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new GaussianSceneException(HttpStatus.BAD_REQUEST, "请选择 3DGS 场景文件");
        }
        if (file.getSize() > MAX_ASSET_BYTES) {
            throw new GaussianSceneException(HttpStatus.BAD_REQUEST, "3DGS 场景文件不能超过 300 MB");
        }
        String fileName = safeFileName(file.getOriginalFilename());
        String extension = extensionOf(fileName);
        String format = FORMATS.get(extension);
        if (format == null) {
            throw new GaussianSceneException(
                    HttpStatus.BAD_REQUEST, "仅支持 PLY、SPZ、SPLAT、KSPLAT 格式的 3DGS 文件");
        }
        Path temp = null;
        try {
            temp = Files.createTempFile("harness-3dgs-", "." + extension);
            file.transferTo(temp);
            validateAssetHeader(temp, extension);
            return new PreparedAsset(temp, fileName, format, Files.size(temp));
        } catch (GaussianSceneException error) {
            deleteFileQuietly(temp);
            throw error;
        } catch (IOException error) {
            deleteFileQuietly(temp);
            throw new GaussianSceneException(
                    HttpStatus.BAD_REQUEST, "读取 3DGS 上传文件失败", error);
        }
    }

    private void validateAssetHeader(Path path, String extension) throws IOException {
        long size = Files.size(path);
        if (size <= 0) {
            throw new GaussianSceneException(HttpStatus.BAD_REQUEST, "3DGS 场景文件不能为空");
        }
        if ("ply".equals(extension)) {
            try (InputStream input = Files.newInputStream(path)) {
                byte[] header = input.readNBytes(3);
                String magic = new String(header, StandardCharsets.US_ASCII);
                if (!"ply".equals(magic)) {
                    throw new GaussianSceneException(
                            HttpStatus.BAD_REQUEST, "PLY 文件头不合法，请上传有效的 3DGS PLY 文件");
                }
            }
        }
        if ("splat".equals(extension) && size < 32) {
            throw new GaussianSceneException(HttpStatus.BAD_REQUEST, "SPLAT 文件内容不完整");
        }
    }

    private StoredObject storeAsset(String sceneId, PreparedAsset prepared) {
        try {
            return storage.storeGaussianScene(
                    sceneId,
                    "v-" + UUID.randomUUID().toString().replace("-", ""),
                    prepared.fileName(),
                    prepared.path(),
                    "application/octet-stream");
        } catch (RuntimeException error) {
            throw new GaussianSceneException(
                    HttpStatus.SERVICE_UNAVAILABLE, "保存 3DGS 场景资源失败", error);
        }
    }

    private void applyAsset(
            GaussianSceneEntity entity, PreparedAsset prepared, StoredObject stored) {
        entity.setObjectKey(stored.objectKey());
        entity.setAssetFileName(prepared.fileName());
        entity.setAssetFormat(prepared.format());
        entity.setAssetContentType(stored.contentType());
        entity.setAssetSizeBytes(prepared.size());
        entity.setAssetSha256(stored.sha256());
    }

    private SceneView view(GaussianSceneEntity entity) {
        return new SceneView(
                entity.getId(),
                entity.getName(),
                entity.getDescription(),
                entity.getAssetFileName(),
                entity.getAssetFormat(),
                entity.getAssetContentType(),
                entity.getAssetSizeBytes(),
                entity.getAssetSha256(),
                entity.getStatus(),
                entity.getEnabled(),
                entity.getAgentId(),
                entity.getDigitalHumanProfileId(),
                entity.getCameraConfig(),
                entity.getSortOrder(),
                entity.getCreatedBy(),
                entity.getUpdatedBy(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }

    private String normalizeCameraConfig(String value) {
        String raw = value == null ? "" : value.trim();
        if (raw.isEmpty() || "{}".equals(raw)) return null;
        if (raw.length() > 4000) {
            throw new GaussianSceneException(HttpStatus.BAD_REQUEST, "相机配置不能超过 4000 个字符");
        }
        try {
            JsonNode node = objectMapper.readTree(raw);
            if (node == null || !node.isObject()) {
                throw new GaussianSceneException(HttpStatus.BAD_REQUEST, "相机配置必须是 JSON 对象");
            }
            return objectMapper.writeValueAsString(node);
        } catch (JsonProcessingException error) {
            throw new GaussianSceneException(HttpStatus.BAD_REQUEST, "相机配置不是有效的 JSON");
        }
    }

    private Long optionalPositive(Long value, String message) {
        if (value == null) return null;
        if (value <= 0) throw new GaussianSceneException(HttpStatus.BAD_REQUEST, message);
        return value;
    }

    private String required(String value, String message, int maxLength) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) throw new GaussianSceneException(HttpStatus.BAD_REQUEST, message);
        if (text.length() > maxLength) {
            throw new GaussianSceneException(
                    HttpStatus.BAD_REQUEST, message + "（长度不能超过 " + maxLength + "）");
        }
        return text;
    }

    private String optional(String value, int maxLength) {
        String text = value == null ? "" : value.trim();
        if (text.length() > maxLength) {
            throw new GaussianSceneException(
                    HttpStatus.BAD_REQUEST, "字段长度不能超过 " + maxLength);
        }
        return text.isEmpty() ? null : text;
    }

    private String operator(String value) {
        String text = value == null ? "" : value.trim();
        return text.isEmpty() ? "system" : text;
    }

    private String safeFileName(String original) {
        String raw = original == null ? "" : original.replace('\\', '/');
        int separator = raw.lastIndexOf('/');
        String value = separator >= 0 ? raw.substring(separator + 1) : raw;
        value = value.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").trim();
        if (value.isBlank() || ".".equals(value) || "..".equals(value)) value = "scene";
        return value.length() > 180 ? value.substring(0, 180) : value;
    }

    private String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private void deleteFileQuietly(Path path) {
        if (path == null) return;
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // 临时文件清理失败不影响请求结果。
        }
    }

    private void deleteObjectQuietly(StoredObject stored) {
        if (stored == null || stored.objectKey() == null) return;
        try {
            storage.delete(stored.objectKey());
        } catch (RuntimeException ignored) {
            // 清理失败保留由后台回收。
        }
    }
}
