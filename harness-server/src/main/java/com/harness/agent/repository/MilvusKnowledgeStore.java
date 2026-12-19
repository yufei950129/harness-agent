package com.harness.agent.repository;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.harness.agent.config.RagProperties;
import io.milvus.v2.client.ConnectConfig;
import io.milvus.v2.client.MilvusClientV2;
import io.milvus.v2.common.ConsistencyLevel;
import io.milvus.v2.common.DataType;
import io.milvus.v2.common.IndexParam;
import io.milvus.v2.service.collection.request.AddFieldReq;
import io.milvus.v2.service.collection.request.CreateCollectionReq;
import io.milvus.v2.service.collection.request.HasCollectionReq;
import io.milvus.v2.service.collection.request.LoadCollectionReq;
import io.milvus.v2.service.utility.request.FlushReq;
import io.milvus.v2.service.vector.request.DeleteReq;
import io.milvus.v2.service.vector.request.InsertReq;
import io.milvus.v2.service.vector.request.QueryReq;
import io.milvus.v2.service.vector.request.SearchReq;
import io.milvus.v2.service.vector.request.data.FloatVec;
import io.milvus.v2.service.vector.response.SearchResp;
import io.milvus.v2.service.vector.response.QueryResp;
import jakarta.annotation.PreDestroy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Milvus 3.0.x 向量集合管理。 */
@Component
public class MilvusKnowledgeStore {

    /** 主键字段名。 */
    private static final String ID_FIELD = "id";
    /** 向量字段名。 */
    private static final String VECTOR_FIELD = "vector";
    /** 知识库 ID 字段名。 */
    private static final String KB_FIELD = "kb_id";
    /** 文档 ID 字段名。 */
    private static final String DOCUMENT_FIELD = "document_id";
    /** 归属用户字段名。 */
    private static final String OWNER_FIELD = "owner";
    /** 分块序号字段名。 */
    private static final String CHUNK_FIELD = "chunk_index";
    /** 来源文件名字段名。 */
    private static final String SOURCE_FIELD = "source_name";
    /** 分块内容字段名。 */
    private static final String CONTENT_FIELD = "content";

    /** RAG 配置。 */
    private final RagProperties properties;
    /** Milvus 响应 JSON 解析器。 */
    private final Gson gson = new Gson();
    /** 懒加载的 Milvus 客户端。 */
    private volatile MilvusClientV2 client;
    /** 集合是否已初始化。 */
    private volatile boolean ready;

    /** 注入 RAG 配置。 */
    public MilvusKnowledgeStore(RagProperties properties) {
        this.properties = properties;
    }

    /** 检索命中：来源文档标识、内容、分块序号与相似度。 */
    public record Hit(
            String documentId,
            String sourceName,
            String content,
            int chunkIndex,
            float score) {}

    /** 文档分块内容视图。 */
    public record Chunk(int chunkIndex, String sourceName, String content) {}

    /** 替换文档全部向量分块。 */
    public void replaceDocument(
            Long knowledgeBaseId,
            String documentId,
            String owner,
            String sourceName,
            List<String> chunks,
            List<float[]> vectors) {
        ensureReady();
        if (chunks.size() != vectors.size()) {
            throw new IllegalArgumentException("文档分块数与向量数不一致");
        }
        deleteDocument(knowledgeBaseId, documentId, owner);
        if (chunks.isEmpty()) return;

        List<JsonObject> rows = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i += 1) {
            JsonObject row = new JsonObject();
            row.addProperty(KB_FIELD, knowledgeBaseId);
            row.addProperty(DOCUMENT_FIELD, documentId);
            row.addProperty(OWNER_FIELD, owner);
            row.addProperty(CHUNK_FIELD, i);
            row.addProperty(SOURCE_FIELD, sourceName);
            row.addProperty(CONTENT_FIELD, chunks.get(i));
            row.add(VECTOR_FIELD, gson.toJsonTree(vectors.get(i)));
            rows.add(row);
        }
        client().insert(
                InsertReq.builder()
                        .databaseName(databaseName())
                        .collectionName(collectionName())
                        .data(rows)
                        .build());
        client().flush(
                FlushReq.builder()
                        .databaseName(databaseName())
                        .collectionNames(List.of(collectionName()))
                        .build());
    }

    /** 在可见文档范围内做向量相似度检索。 */
    public List<Hit> search(
            Long knowledgeBaseId,
            String owner,
            float[] queryVector,
            int topK,
            List<String> documentIds) {
        ensureReady();
        if (documentIds == null || documentIds.isEmpty()) return List.of();
        String documentFilter =
                documentIds.stream()
                        .map(MilvusKnowledgeStore::quote)
                        .collect(java.util.stream.Collectors.joining(",", "[", "]"));
        SearchResp response =
                client().search(
                        SearchReq.builder()
                                .databaseName(databaseName())
                                .collectionName(collectionName())
                                .data(List.of(new FloatVec(queryVector)))
                                .filter(
                                        KB_FIELD
                                                + " == "
                                                + knowledgeBaseId
                                                + " and "
                                                + OWNER_FIELD
                                                + " == "
                                                + quote(owner)
                                                + " and "
                                                + DOCUMENT_FIELD
                                                + " in "
                                                + documentFilter)
                                .limit(Math.max(1, topK))
                                .outputFields(
                                        List.of(
                                                DOCUMENT_FIELD,
                                                SOURCE_FIELD,
                                                CONTENT_FIELD,
                                                CHUNK_FIELD))
                                .consistencyLevel(ConsistencyLevel.STRONG)
                                .build());
        List<Hit> hits = new ArrayList<>();
        for (List<SearchResp.SearchResult> results : response.getSearchResults()) {
            for (SearchResp.SearchResult result : results) {
                float score = result.getScore() == null ? 0f : result.getScore();
                Map<String, Object> entity = result.getEntity();
                hits.add(
                        new Hit(
                                stringValue(entity.get(DOCUMENT_FIELD)),
                                stringValue(entity.get(SOURCE_FIELD)),
                                stringValue(entity.get(CONTENT_FIELD)),
                                intValue(entity.get(CHUNK_FIELD)),
                                score));
            }
        }
        return hits;
    }

    /** 查询文档的全部分块内容。 */
    public List<Chunk> listDocumentChunks(
            Long knowledgeBaseId, String owner, String documentId) {
        ensureReady();
        QueryResp response =
                client().query(
                        QueryReq.builder()
                                .databaseName(databaseName())
                                .collectionName(collectionName())
                                .filter(
                                        KB_FIELD
                                                + " == "
                                                + knowledgeBaseId
                                                + " and "
                                                + OWNER_FIELD
                                                + " == "
                                                + quote(owner)
                                                + " and "
                                                + DOCUMENT_FIELD
                                                + " == "
                                                + quote(documentId))
                                .outputFields(
                                        List.of(CHUNK_FIELD, SOURCE_FIELD, CONTENT_FIELD))
                                .consistencyLevel(ConsistencyLevel.STRONG)
                                .limit(5_000)
                                .build());
        return response.getQueryResults().stream()
                .map(QueryResp.QueryResult::getEntity)
                .map(
                        entity ->
                                new Chunk(
                                        intValue(entity.get(CHUNK_FIELD)),
                                        stringValue(entity.get(SOURCE_FIELD)),
                                        stringValue(entity.get(CONTENT_FIELD))))
                .sorted(java.util.Comparator.comparingInt(Chunk::chunkIndex))
                .toList();
    }

    /** 删除文档全部向量。 */
    public void deleteDocument(Long knowledgeBaseId, String documentId, String owner) {
        ensureReady();
        client().delete(
                DeleteReq.builder()
                        .databaseName(databaseName())
                        .collectionName(collectionName())
                        .filter(
                                KB_FIELD
                                        + " == "
                                        + knowledgeBaseId
                                        + " and "
                                        + DOCUMENT_FIELD
                                        + " == "
                                        + quote(documentId)
                                        + " and "
                                        + OWNER_FIELD
                                        + " == "
                                        + quote(owner))
                        .build());
    }

    /** 删除知识库全部向量。 */
    public void deleteKnowledgeBase(Long knowledgeBaseId, String owner) {
        ensureReady();
        client().delete(
                DeleteReq.builder()
                        .databaseName(databaseName())
                        .collectionName(collectionName())
                        .filter(
                                KB_FIELD
                                        + " == "
                                        + knowledgeBaseId
                                        + " and "
                                        + OWNER_FIELD
                                        + " == "
                                        + quote(owner))
                        .build());
    }

    /** 校验 Milvus 启用状态并确保集合已初始化。 */
    private void ensureReady() {
        RagProperties.Milvus config = properties.getMilvus();
        if (!config.isEnabled()) {
            throw new IllegalStateException("Milvus 知识库未启用");
        }
        if (ready) return;
        synchronized (this) {
            if (ready) return;
            try {
                MilvusClientV2 current = client();
                boolean exists =
                        current.hasCollection(
                                HasCollectionReq.builder()
                                        .databaseName(databaseName())
                                        .collectionName(collectionName())
                                        .build());
                if (!exists) {
                    createCollection();
                }
                current.loadCollection(
                        LoadCollectionReq.builder()
                                .databaseName(databaseName())
                                .collectionName(collectionName())
                                .build());
                ready = true;
            } catch (RuntimeException error) {
                // 多个副本可能同时初始化，另一个副本已建好时继续使用现有集合。
                try {
                    if (client().hasCollection(
                            HasCollectionReq.builder()
                                    .databaseName(databaseName())
                                    .collectionName(collectionName())
                                    .build())) {
                        ready = true;
                        return;
                    }
                } catch (RuntimeException ignored) {
                    // 保留首次错误，便于返回明确的 Milvus 连接问题。
                }
                throw new IllegalStateException(
                        "连接 Milvus 或初始化集合失败：" + safeMessage(error), error);
            }
        }
    }

    /** 创建向量集合与索引。 */
    private void createCollection() {
        CreateCollectionReq.CollectionSchema schema =
                CreateCollectionReq.CollectionSchema.builder().build();
        schema.addField(
                AddFieldReq.builder()
                        .fieldName(ID_FIELD)
                        .dataType(DataType.Int64)
                        .isPrimaryKey(Boolean.TRUE)
                        .autoID(Boolean.TRUE)
                        .build());
        schema.addField(
                AddFieldReq.builder()
                        .fieldName(VECTOR_FIELD)
                        .dataType(DataType.FloatVector)
                        .dimension(properties.getEmbedding().getDashscope().getDimension())
                        .build());
        schema.addField(
                AddFieldReq.builder()
                        .fieldName(KB_FIELD)
                        .dataType(DataType.Int64)
                        .build());
        schema.addField(
                AddFieldReq.builder()
                        .fieldName(DOCUMENT_FIELD)
                        .dataType(DataType.VarChar)
                        .maxLength(64)
                        .build());
        schema.addField(
                AddFieldReq.builder()
                        .fieldName(OWNER_FIELD)
                        .dataType(DataType.VarChar)
                        .maxLength(128)
                        .build());
        schema.addField(
                AddFieldReq.builder()
                        .fieldName(CHUNK_FIELD)
                        .dataType(DataType.Int64)
                        .build());
        schema.addField(
                AddFieldReq.builder()
                        .fieldName(SOURCE_FIELD)
                        .dataType(DataType.VarChar)
                        .maxLength(1024)
                        .build());
        schema.addField(
                AddFieldReq.builder()
                        .fieldName(CONTENT_FIELD)
                        .dataType(DataType.VarChar)
                        .maxLength(65535)
                        .build());

        List<IndexParam> indexes = new ArrayList<>();
        indexes.add(
                IndexParam.builder()
                        .fieldName(VECTOR_FIELD)
                        .indexType(IndexParam.IndexType.AUTOINDEX)
                        .metricType(IndexParam.MetricType.COSINE)
                        .build());
        indexes.add(
                IndexParam.builder()
                        .fieldName(KB_FIELD)
                        .indexType(IndexParam.IndexType.INVERTED)
                        .build());
        indexes.add(
                IndexParam.builder()
                        .fieldName(DOCUMENT_FIELD)
                        .indexType(IndexParam.IndexType.INVERTED)
                        .build());
        client().createCollection(
                CreateCollectionReq.builder()
                        .databaseName(databaseName())
                        .collectionName(collectionName())
                        .collectionSchema(schema)
                        .indexParams(indexes)
                        .consistencyLevel(ConsistencyLevel.BOUNDED)
                        .build());
    }

    /** 返回 Milvus 数据库名。 */
    private String databaseName() {
        return properties.getMilvus().getDatabaseName();
    }

    /** 返回 Milvus 集合名。 */
    private String collectionName() {
        return properties.getMilvus().getCollectionName();
    }

    /** 懒加载并返回 Milvus 客户端。 */
    private MilvusClientV2 client() {
        MilvusClientV2 current = client;
        if (current != null) return current;
        synchronized (this) {
            if (client == null) {
                client = new MilvusClientV2(
                        ConnectConfig.builder()
                                .uri(properties.getMilvus().getUri())
                                .build());
            }
            return client;
        }
    }

    /** 转义并包裹过滤表达式字符串值。 */
    private static String quote(String value) {
        return "\""
                + String.valueOf(value)
                        .replace("\\", "\\\\")
                        .replace("\"", "\\\"")
                + "\"";
    }

    /** 安全转换字符串字段值。 */
    private static String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    /** 安全转换整数字段值。 */
    private static int intValue(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    /** 提取异常摘要信息。 */
    private static String safeMessage(Exception error) {
        String message = error.getMessage();
        if (message == null || message.isBlank()) return error.getClass().getSimpleName();
        return message.length() > 400 ? message.substring(0, 400) : message;
    }

    /** 关闭 Milvus 客户端连接。 */
    @PreDestroy
    public void close() {
        MilvusClientV2 current = client;
        if (current == null) return;
        try {
            current.close(5);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }
}
