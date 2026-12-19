package com.harness.agent.knowledge;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.harness.agent.config.RagProperties;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;

/** DashScope OpenAI 兼容 Embedding 客户端。 */
@Component
public class DashScopeEmbeddingClient {

    /** 单次批量向量化的文本条数上限。 */
    private static final int BATCH_SIZE = 10;

    /** RAG 配置。 */
    private final RagProperties properties;
    /** JSON 序列化器。 */
    private final ObjectMapper objectMapper;
    /** 复用连接池的 HTTP 客户端。 */
    private final HttpClient http =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(15))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();

    /** 注入 RAG 配置与 JSON 序列化器。 */
    public DashScopeEmbeddingClient(RagProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /** 向量化单条文本。 */
    public float[] embedOne(String text) {
        return embed(List.of(text)).get(0);
    }

    /** 批量向量化；DashScope 批量接口单次最多接收 10 段文本。 */
    public List<float[]> embed(List<String> texts) {
        if (texts == null || texts.isEmpty()) return List.of();
        RagProperties.Dashscope config = properties.getEmbedding().getDashscope();
        String apiKey = config.getApiKey() == null ? "" : config.getApiKey().trim();
        if (apiKey.isEmpty()) {
            throw new IllegalStateException(
                    "未配置 DASHSCOPE_API_KEY，无法生成文档向量。请配置后重试。");
        }

        List<float[]> vectors = new ArrayList<>(texts.size());
        for (int offset = 0; offset < texts.size(); offset += BATCH_SIZE) {
            int end = Math.min(texts.size(), offset + BATCH_SIZE);
            vectors.addAll(
                    requestBatch(
                            config,
                            apiKey,
                            texts.subList(offset, end)));
        }
        if (vectors.size() != texts.size()) {
            throw new IllegalStateException(
                    "向量服务返回数量不匹配：期望 " + texts.size() + "，实际 " + vectors.size());
        }
        return vectors;
    }

    /** 调用 DashScope 批量接口向量化一批文本。 */
    private List<float[]> requestBatch(
            RagProperties.Dashscope config, String apiKey, List<String> batch) {
        try {
            ObjectNode payload = objectMapper.createObjectNode();
            payload.put("model", config.getModel());
            payload.put("dimensions", config.getDimension());
            payload.put("encoding_format", "float");
            ArrayNode input = payload.putArray("input");
            for (String text : batch) input.add(text);

            HttpRequest request =
                    HttpRequest.newBuilder()
                            .uri(URI.create(config.getEndpoint()))
                            .timeout(Duration.ofSeconds(60))
                            .header("Authorization", "Bearer " + apiKey)
                            .header("Content-Type", "application/json")
                            .POST(
                                    HttpRequest.BodyPublishers.ofString(
                                            objectMapper.writeValueAsString(payload)))
                            .build();
            HttpResponse<String> response =
                    http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException(
                        "向量服务返回 HTTP "
                                + response.statusCode()
                                + "："
                                + errorMessage(response.body()));
            }

            JsonNode root = objectMapper.readTree(response.body());
            JsonNode data = root.path("data");
            if (!data.isArray() || data.isEmpty()) {
                throw new IllegalStateException("向量服务没有返回数据");
            }
            List<IndexedVector> indexed = new ArrayList<>();
            for (JsonNode row : data) {
                int index = row.path("index").asInt(indexed.size());
                JsonNode embedding = row.path("embedding");
                if (!embedding.isArray() || embedding.isEmpty()) {
                    throw new IllegalStateException("向量服务返回了空向量");
                }
                if (embedding.size() != config.getDimension()) {
                    throw new IllegalStateException(
                            "向量维度不匹配：期望 "
                                    + config.getDimension()
                                    + "，实际 "
                                    + embedding.size());
                }
                float[] vector = new float[embedding.size()];
                for (int i = 0; i < embedding.size(); i += 1) {
                    vector[i] = (float) embedding.get(i).asDouble();
                }
                indexed.add(new IndexedVector(index, vector));
            }
            indexed.sort(Comparator.comparingInt(IndexedVector::index));
            return indexed.stream().map(IndexedVector::vector).toList();
        } catch (IllegalStateException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException(
                    "调用向量服务失败：" + safeMessage(error), error);
        }
    }

    /** 从错误响应体中提取可读错误信息。 */
    private String errorMessage(String body) {
        try {
            JsonNode root = objectMapper.readTree(body);
            String message =
                    root.path("error").path("message").asText(
                            root.path("message").asText(""));
            if (!message.isBlank()) {
                return message.length() > 300 ? message.substring(0, 300) : message;
            }
        } catch (Exception ignored) {
            // 非 JSON 错误响应使用原始文本。
        }
        String value = body == null ? "" : body.trim();
        return value.length() > 300 ? value.substring(0, 300) : value;
    }

    /** 提取异常摘要信息。 */
    private static String safeMessage(Exception error) {
        String value = error.getMessage();
        return value == null ? error.getClass().getSimpleName() : value;
    }

    /** 带原始序号的向量，用于批量结果排序。 */
    private record IndexedVector(int index, float[] vector) {}
}
