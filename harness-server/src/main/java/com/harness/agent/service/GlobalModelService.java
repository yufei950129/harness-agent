package com.harness.agent.service;

import com.harness.agent.entity.GlobalModelConfigEntity;
import com.harness.agent.repository.GlobalModelConfigRepository;
import com.harness.agent.spi.ModelConfig;
import jakarta.annotation.PostConstruct;
import java.time.Instant;
import java.util.Locale;
import java.util.Set;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/** 全系统唯一的运行时模型配置来源，权威数据保存在运维模型配置表中。 */
@Service
public class GlobalModelService {

    private static final long CONFIG_ID = 1L;
    private static final Set<String> SUPPORTED_PROVIDERS =
            Set.of("openai", "anthropic", "ollama");

    private final GlobalModelConfigRepository configs;
    private final ApplicationEventPublisher events;

    public GlobalModelService(
            GlobalModelConfigRepository configs,
            ApplicationEventPublisher events) {
        this.configs = configs;
        this.events = events;
    }

    /** 首次启动创建唯一配置记录，由管理员在运维“模型配置”中填写。 */
    @PostConstruct
    void initialize() {
        ensureConfig();
    }

    private synchronized GlobalModelConfigEntity ensureConfig() {
        return configs.findById(CONFIG_ID)
                .orElseGet(
                        () -> {
                            GlobalModelConfigEntity entity = new GlobalModelConfigEntity();
                            entity.setId(CONFIG_ID);
                            entity.setProvider("openai");
                            entity.setModelName("");
                            entity.setApiKey("");
                            entity.setBaseUrl("");
                            entity.setCompactionModel(null);
                            entity.setUpdatedBy("system");
                            entity.setUpdatedAt(Instant.now());
                            return configs.save(entity);
                        });
    }

    private GlobalModelConfigEntity current() {
        return configs.findById(CONFIG_ID).orElseGet(this::ensureConfig);
    }

    /** 当前全局模型配置。 */
    public ModelConfig model() {
        GlobalModelConfigEntity value = current();
        return ModelConfig.of(
                value.getProvider(),
                value.getModelName(),
                value.getApiKey() == null ? "" : value.getApiKey(),
                value.getBaseUrl(),
                true);
    }

    public String provider() {
        return current().getProvider();
    }

    public String modelName() {
        return current().getModelName();
    }

    public String baseUrl() {
        return current().getBaseUrl();
    }

    public String compactionModel() {
        String value = current().getCompactionModel();
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** 运维页面读取当前配置，仅管理员权限可访问 API Key。 */
    public ModelSettings settings() {
        GlobalModelConfigEntity value = current();
        return new ModelSettings(
                value.getProvider(),
                value.getModelName(),
                value.getBaseUrl(),
                value.getCompactionModel(),
                value.getApiKey() == null ? "" : value.getApiKey(),
                value.getApiKey() != null && !value.getApiKey().isBlank(),
                value.getUpdatedBy(),
                value.getUpdatedAt());
    }

    /** 运维保存统一配置；请求未提供 API Key 时保留原密钥。 */
    public synchronized ModelSettings update(UpdateModelSettings request, String operator) {
        GlobalModelConfigEntity entity = current();
        String provider = normalizeProvider(request == null ? null : request.provider());
        boolean providerChanged = !provider.equals(entity.getProvider());
        if (!SUPPORTED_PROVIDERS.contains(provider)) {
            throw badRequest("不支持的模型提供方");
        }
        String modelName = required(request.modelName(), "模型名称不能为空");
        String baseUrl = required(request.baseUrl(), "模型服务地址不能为空");
        String compactionModel = optional(request.compactionModel());
        String nextApiKey =
                request.apiKey() == null
                        ? (entity.getApiKey() == null ? "" : entity.getApiKey())
                        : request.apiKey().trim();
        if (!"ollama".equals(provider)
                && (nextApiKey.isBlank()
                        || (providerChanged && (request.apiKey() == null || request.apiKey().isBlank())))) {
            throw badRequest("请填写模型 API Key");
        }
        if (modelName.length() > 128
                || baseUrl.length() > 512
                || nextApiKey.length() > 1024
                || (compactionModel != null && compactionModel.length() > 128)) {
            throw badRequest("模型配置字段长度超出限制");
        }
        entity.setProvider(provider);
        entity.setModelName(modelName);
        entity.setBaseUrl(baseUrl);
        entity.setApiKey(nextApiKey);
        entity.setCompactionModel(compactionModel);
        entity.setUpdatedBy(operator == null || operator.isBlank() ? "system" : operator);
        entity.setUpdatedAt(Instant.now());
        configs.save(entity);
        events.publishEvent(new GlobalModelConfigChangedEvent(provider, modelName));
        return settings();
    }

    private static String normalizeProvider(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static String required(String value, String message) {
        if (value == null || value.isBlank()) throw badRequest(message);
        return value.trim();
    }

    private static String optional(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    /** 运维更新请求。 */
    public record UpdateModelSettings(
            String provider,
            String modelName,
            String baseUrl,
            String compactionModel,
            String apiKey) {}

    /** 运维读取的安全配置视图。 */
    public record ModelSettings(
            String provider,
            String modelName,
            String baseUrl,
            String compactionModel,
            String apiKey,
            boolean apiKeyConfigured,
            String updatedBy,
            Instant updatedAt) {}
}
