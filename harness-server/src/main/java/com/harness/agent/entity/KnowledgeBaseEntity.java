package com.harness.agent.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/** 知识库；可配置为仅创建人可见或本部门及以下部门共享。 */
@Entity
@Table(
        name = "t_kb_knowledge_base",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uk_kb_owner_name",
                        columnNames = {"owner_name", "name"}))
public class KnowledgeBaseEntity {

    /** 主键。 */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 创建人用户名。 */
    @Column(name = "owner_name", nullable = false, length = 128)
    private String ownerName;

    /** 知识库名称，同一创建人下唯一。 */
    @Column(nullable = false, length = 80)
    private String name;

    /** 知识库描述。 */
    @Column(length = 500)
    private String description;

    /** true 仅创建人可见；false 创建人所在部门及下级部门可见。 */
    @Column(name = "is_private", nullable = false, columnDefinition = "boolean default true")
    private boolean privateKnowledge = true;

    /** 向量模型名称。 */
    @Column(name = "embedding_model", nullable = false, length = 80)
    private String embeddingModel;

    /** 向量维度。 */
    @Column(nullable = false)
    private int dimension;

    /** 文档数量统计。 */
    @Column(name = "document_count", nullable = false)
    private int documentCount;

    /** 分块数量统计。 */
    @Column(name = "chunk_count", nullable = false)
    private int chunkCount;

    /** 创建时间。 */
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** 更新时间。 */
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** 返回主键。 */
    public Long getId() {
        return id;
    }

    /** 设置主键。 */
    public void setId(Long id) {
        this.id = id;
    }

    /** 返回创建人用户名。 */
    public String getOwnerName() {
        return ownerName;
    }

    /** 设置创建人用户名。 */
    public void setOwnerName(String ownerName) {
        this.ownerName = ownerName;
    }

    /** 返回知识库名称。 */
    public String getName() {
        return name;
    }

    /** 设置知识库名称。 */
    public void setName(String name) {
        this.name = name;
    }

    /** 返回知识库描述。 */
    public String getDescription() {
        return description;
    }

    /** 设置知识库描述。 */
    public void setDescription(String description) {
        this.description = description;
    }

    /** 返回是否仅创建人可见。 */
    public boolean isPrivateKnowledge() {
        return privateKnowledge;
    }

    /** 设置是否仅创建人可见。 */
    public void setPrivateKnowledge(boolean privateKnowledge) {
        this.privateKnowledge = privateKnowledge;
    }

    /** 返回向量模型名称。 */
    public String getEmbeddingModel() {
        return embeddingModel;
    }

    /** 设置向量模型名称。 */
    public void setEmbeddingModel(String embeddingModel) {
        this.embeddingModel = embeddingModel;
    }

    /** 返回向量维度。 */
    public int getDimension() {
        return dimension;
    }

    /** 设置向量维度。 */
    public void setDimension(int dimension) {
        this.dimension = dimension;
    }

    /** 返回文档数量。 */
    public int getDocumentCount() {
        return documentCount;
    }

    /** 设置文档数量。 */
    public void setDocumentCount(int documentCount) {
        this.documentCount = documentCount;
    }

    /** 返回分块数量。 */
    public int getChunkCount() {
        return chunkCount;
    }

    /** 设置分块数量。 */
    public void setChunkCount(int chunkCount) {
        this.chunkCount = chunkCount;
    }

    /** 返回创建时间。 */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** 设置创建时间。 */
    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    /** 返回更新时间。 */
    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** 设置更新时间。 */
    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}
