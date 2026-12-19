package com.harness.agent.service;

import com.harness.agent.config.RagProperties;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import com.harness.agent.knowledge.DashScopeEmbeddingClient;

/**
 * 知识库向量化入口。
 *
 * <p>生产环境使用 DashScope；本地或离线部署可切换为无需外部密钥的
 * 字符 n-gram 哈希向量，仍保持固定维度并可写入 Milvus。</p>
 */
@Service
public class KnowledgeEmbeddingService {

    /** RAG 配置。 */
    private final RagProperties properties;
    /** DashScope 向量客户端。 */
    private final DashScopeEmbeddingClient dashscope;

    /** 注入 RAG 配置与 DashScope 客户端。 */
    public KnowledgeEmbeddingService(
            RagProperties properties, DashScopeEmbeddingClient dashscope) {
        this.properties = properties;
        this.dashscope = dashscope;
    }

    /** 返回当前生效的向量模型名称。 */
    public String modelName() {
        return localEnabled()
                ? "local-hash-v1"
                : properties.getEmbedding().getDashscope().getModel();
    }

    /** 返回向量维度。 */
    public int dimension() {
        return properties.getEmbedding().getDashscope().getDimension();
    }

    /** 向量化单条文本。 */
    public float[] embedOne(String text) {
        return embed(List.of(text)).get(0);
    }

    /** 批量向量化，本地模式使用哈希向量。 */
    public List<float[]> embed(List<String> texts) {
        if (texts == null || texts.isEmpty()) return List.of();
        if (!localEnabled()) return dashscope.embed(texts);
        List<float[]> vectors = new ArrayList<>(texts.size());
        for (String text : texts) vectors.add(localVector(text, dimension()));
        return vectors;
    }

    /** 判断是否启用本地哈希向量模式。 */
    private boolean localEnabled() {
        return "local".equalsIgnoreCase(properties.getEmbedding().getProvider());
    }

    /** 生成中文双字组与单词特征的本地哈希向量。 */
    private static float[] localVector(String text, int dimension) {
        float[] vector = new float[Math.max(64, dimension)];
        String source = text == null ? "" : text;
        StringBuilder han = new StringBuilder();
        StringBuilder word = new StringBuilder();
        for (int i = 0; i <= source.length(); i += 1) {
            char current = i < source.length() ? source.charAt(i) : ' ';
            if (isHan(current)) {
                flushWord(word, vector);
                han.append(current);
            } else if (Character.isLetterOrDigit(current)) {
                flushHan(han, vector);
                word.append(Character.toLowerCase(current));
            } else {
                flushHan(han, vector);
                flushWord(word, vector);
            }
        }
        normalize(vector);
        return vector;
    }

    /** 将汉字缓冲区的单字与 n-gram 特征写入向量。 */
    private static void flushHan(StringBuilder buffer, float[] vector) {
        if (buffer.isEmpty()) return;
        String text = buffer.toString();
        for (int i = 0; i < text.length(); i += 1) {
            addFeature(vector, String.valueOf(text.charAt(i)), 0.45f);
            if (i + 1 < text.length()) {
                addFeature(vector, text.substring(i, i + 2), 1.0f);
            }
            if (i + 2 < text.length()) {
                addFeature(vector, text.substring(i, i + 3), 0.3f);
            }
        }
        buffer.setLength(0);
    }

    /** 将英文单词缓冲区的词与字符组特征写入向量。 */
    private static void flushWord(StringBuilder buffer, float[] vector) {
        if (buffer.isEmpty()) return;
        String word = buffer.toString();
        addFeature(vector, "w:" + word, 1.4f);
        if (word.length() > 3) {
            for (int i = 0; i + 3 <= word.length(); i += 1) {
                addFeature(vector, "g:" + word.substring(i, i + 3), 0.25f);
            }
        }
        buffer.setLength(0);
    }

    /** 以 FNV 哈希把特征按权重累加到向量槽位。 */
    private static void addFeature(float[] vector, String feature, float weight) {
        long hash = 0xcbf29ce484222325L;
        for (int i = 0; i < feature.length(); i += 1) {
            hash ^= feature.charAt(i);
            hash *= 0x100000001b3L;
        }
        int index = (int) Math.floorMod(hash, vector.length);
        float sign = (hash & (1L << 40)) == 0 ? 1f : -1f;
        vector[index] += weight * sign;
    }

    /** 向量 L2 归一化。 */
    private static void normalize(float[] vector) {
        double sum = 0;
        for (float value : vector) sum += value * value;
        if (sum <= 0) return;
        float norm = (float) Math.sqrt(sum);
        for (int i = 0; i < vector.length; i += 1) vector[i] /= norm;
    }

    /** 判断字符是否汉字。 */
    private static boolean isHan(char value) {
        return Character.UnicodeScript.of(value) == Character.UnicodeScript.HAN;
    }
}

