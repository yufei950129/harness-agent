package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** 运维统一模型配置，全系统只保留一条记录。 */
@Entity
@Table(name = "t_global_model_config")
public class GlobalModelConfigEntity {

    /** 固定主键。 */
    @Id
    private Long id = 1L;

    /** 模型提供方。 */
    @Column(nullable = false, length = 32)
    private String provider = "openai";

    /** 模型名称。 */
    @Column(nullable = false, length = 128)
    private String modelName = "";

    /** 模型 API Key。 */
    @Column(length = 1024)
    private String apiKey = "";

    /** 模型服务地址。 */
    @Column(nullable = false, length = 512)
    private String baseUrl = "";

    /** 可选的上下文压缩模型名称。 */
    @Column(length = 128)
    private String compactionModel;

    /** 最近修改人。 */
    @Column(length = 64)
    private String updatedBy;

    /** 最近修改时间。 */
    @Column(nullable = false)
    private Instant updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getCompactionModel() {
        return compactionModel;
    }

    public void setCompactionModel(String compactionModel) {
        this.compactionModel = compactionModel;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(String updatedBy) {
        this.updatedBy = updatedBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
