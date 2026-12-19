package com.harness.agent.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 知识库、文档解析、向量化与 Milvus 检索配置。 */
@ConfigurationProperties(prefix = "rag")
public class RagProperties {

    /** Milvus 连接配置。 */
    private Milvus milvus = new Milvus();
    /** 向量化配置。 */
    private Embedding embedding = new Embedding();
    /** 文档分块配置。 */
    private Chunk chunk = new Chunk();
    /** 检索配置。 */
    private Retriever retriever = new Retriever();
    /** 索引任务配置。 */
    private Index index = new Index();
    /** 扫描件 RapidOCR 配置。 */
    private Ocr ocr = new Ocr();

    /** 返回 Milvus 配置。 */
    public Milvus getMilvus() {
        return milvus;
    }

    /** 设置 Milvus 配置。 */
    public void setMilvus(Milvus milvus) {
        this.milvus = milvus;
    }

    /** 返回向量化配置。 */
    public Embedding getEmbedding() {
        return embedding;
    }

    /** 设置向量化配置。 */
    public void setEmbedding(Embedding embedding) {
        this.embedding = embedding;
    }

    /** 返回分块配置。 */
    public Chunk getChunk() {
        return chunk;
    }

    /** 设置分块配置。 */
    public void setChunk(Chunk chunk) {
        this.chunk = chunk;
    }

    /** 返回检索配置。 */
    public Retriever getRetriever() {
        return retriever;
    }

    /** 设置检索配置。 */
    public void setRetriever(Retriever retriever) {
        this.retriever = retriever;
    }

    /** 返回索引任务配置。 */
    public Index getIndex() {
        return index;
    }

    /** 设置索引任务配置。 */
    public void setIndex(Index index) {
        this.index = index;
    }

    /** 返回 OCR 配置。 */
    public Ocr getOcr() {
        return ocr;
    }

    /** 设置 OCR 配置。 */
    public void setOcr(Ocr ocr) {
        this.ocr = ocr == null ? new Ocr() : ocr;
    }

    /** Milvus 服务端连接配置。 */
    public static class Milvus {
        /** 是否启用 Milvus 检索。 */
        private boolean enabled = true;
        /** Milvus 服务地址。 */
        private String uri = "http://localhost:19530";
        /** Milvus 数据库名。 */
        private String databaseName = "default";
        /** Collection 名称。 */
        private String collectionName = "knowledge_base";

        /** 返回是否启用。 */
        public boolean isEnabled() {
            return enabled;
        }

        /** 设置是否启用。 */
        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        /** 返回服务地址。 */
        public String getUri() {
            return uri;
        }

        /** 设置服务地址。 */
        public void setUri(String uri) {
            this.uri = uri;
        }

        /** 返回数据库名。 */
        public String getDatabaseName() {
            return databaseName;
        }

        /** 设置数据库名。 */
        public void setDatabaseName(String databaseName) {
            this.databaseName = databaseName;
        }

        /** 返回 Collection 名称。 */
        public String getCollectionName() {
            return collectionName;
        }

        /** 设置 Collection 名称。 */
        public void setCollectionName(String collectionName) {
            this.collectionName = collectionName;
        }
    }

    /** 向量化模型配置。 */
    public static class Embedding {
        /** 向量提供方：local 或 dashscope。 */
        private String provider = "dashscope";
        /** DashScope 向量配置。 */
        private Dashscope dashscope = new Dashscope();

        /** 返回向量提供方。 */
        public String getProvider() {
            return provider;
        }

        /** 设置向量提供方。 */
        public void setProvider(String provider) {
            this.provider = provider;
        }

        /** 返回 DashScope 配置。 */
        public Dashscope getDashscope() {
            return dashscope;
        }

        /** 设置 DashScope 配置。 */
        public void setDashscope(Dashscope dashscope) {
            this.dashscope = dashscope;
        }
    }

    /** DashScope 向量服务配置。 */
    public static class Dashscope {
        /** DashScope API Key。 */
        private String apiKey = "";
        /** 向量模型名称。 */
        private String model = "text-embedding-v3";
        /** 向量维度。 */
        private int dimension = 1024;
        /** 向量服务地址。 */
        private String endpoint =
                "https://dashscope.aliyuncs.com/compatible-mode/v1/embeddings";

        /** 返回 API Key。 */
        public String getApiKey() {
            return apiKey;
        }

        /** 设置 API Key。 */
        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        /** 返回向量模型名称。 */
        public String getModel() {
            return model;
        }

        /** 设置向量模型名称。 */
        public void setModel(String model) {
            this.model = model;
        }

        /** 返回向量维度。 */
        public int getDimension() {
            return dimension;
        }

        /** 设置向量维度。 */
        public void setDimension(int dimension) {
            this.dimension = dimension;
        }

        /** 返回向量服务地址。 */
        public String getEndpoint() {
            return endpoint;
        }

        /** 设置向量服务地址。 */
        public void setEndpoint(String endpoint) {
            this.endpoint = endpoint;
        }
    }

    /** 文档分块配置。 */
    public static class Chunk {
        /** 单块最大字符数。 */
        private int size = 512;
        /** 相邻块重叠字符数。 */
        private int overlap = 50;
        /** 单文档最多提取字符数。 */
        private int maxExtractedChars = 5_000_000;

        /** 返回单块大小。 */
        public int getSize() {
            return size;
        }

        /** 设置单块大小。 */
        public void setSize(int size) {
            this.size = size;
        }

        /** 返回重叠字符数。 */
        public int getOverlap() {
            return overlap;
        }

        /** 设置重叠字符数。 */
        public void setOverlap(int overlap) {
            this.overlap = overlap;
        }

        /** 返回单文档最多提取字符数。 */
        public int getMaxExtractedChars() {
            return maxExtractedChars;
        }

        /** 设置单文档最多提取字符数。 */
        public void setMaxExtractedChars(int maxExtractedChars) {
            this.maxExtractedChars = maxExtractedChars;
        }
    }

    /** 检索参数配置。 */
    public static class Retriever {
        /** 返回最相关的 Top K 条数。 */
        private int topK = 5;
        /** 相似度阈值，低于该值的结果被过滤。 */
        private double scoreThreshold = 0.3;

        /** 返回 Top K 条数。 */
        public int getTopK() {
            return topK;
        }

        /** 设置 Top K 条数。 */
        public void setTopK(int topK) {
            this.topK = topK;
        }

        /** 返回相似度阈值。 */
        public double getScoreThreshold() {
            return scoreThreshold;
        }

        /** 设置相似度阈值。 */
        public void setScoreThreshold(double scoreThreshold) {
            this.scoreThreshold = scoreThreshold;
        }
    }

    /** 索引任务轮询配置。 */
    public static class Index {
        /** 多副本后台任务领取间隔（毫秒）。 */
        private long pollMillis = 2_000;

        /** 返回轮询间隔。 */
        public long getPollMillis() {
            return pollMillis;
        }

        /** 设置轮询间隔。 */
        public void setPollMillis(long pollMillis) {
            this.pollMillis = pollMillis;
        }
    }

    /** RapidOCR 独立服务配置。 */
    public static class Ocr {
        /** 是否启用扫描 PDF OCR。 */
        private boolean enabled = true;
        /** 可选外部模型目录；为空时使用后端 Jar 内置的 PP-OCRv6 模型。 */
        private String modelDir = "";
        /** PDF 页面渲染 DPI。 */
        private int renderDpi = 200;
        /** 单个 PDF 最多 OCR 的页数，避免超大文档耗尽内存。 */
        private int maxPages = 80;
        /** 低于该置信度的识别行会被忽略。 */
        private float minConfidence = 0.45f;
        /** 去除水印后少于该字符数时判定为扫描件并触发 OCR。 */
        private int minTextChars = 120;
        /** OCR 结果少于该字符数时视为没有识别到正文。 */
        private int minRecognizedChars = 20;
        /** 无明确水印时低于该字符数也尝试 OCR。 */
        private int minDenseTextChars = 20;
        /** 仅用于清除扫描软件水印的逐行正则，不删除正文中的普通句子。 */
        private List<String> watermarkPatterns =
                List.of(
                        "^由?\\s*扫\\s*描\\s*全\\s*能\\s*王\\s*扫\\s*描\\s*创\\s*建$",
                        "^CamScanner(?:\\s+Scanner)?(?:\\s+Created)?$");

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getModelDir() {
            return modelDir;
        }

        public void setModelDir(String modelDir) {
            this.modelDir = modelDir;
        }

        public int getRenderDpi() {
            return renderDpi;
        }

        public void setRenderDpi(int renderDpi) {
            this.renderDpi = renderDpi;
        }

        public int getMaxPages() {
            return maxPages;
        }

        public void setMaxPages(int maxPages) {
            this.maxPages = maxPages;
        }

        public float getMinConfidence() {
            return minConfidence;
        }

        public void setMinConfidence(float minConfidence) {
            this.minConfidence = minConfidence;
        }

        public int getMinTextChars() {
            return minTextChars;
        }

        public void setMinTextChars(int minTextChars) {
            this.minTextChars = minTextChars;
        }

        public int getMinRecognizedChars() {
            return minRecognizedChars;
        }

        public void setMinRecognizedChars(int minRecognizedChars) {
            this.minRecognizedChars = minRecognizedChars;
        }

        public int getMinDenseTextChars() {
            return minDenseTextChars;
        }

        public void setMinDenseTextChars(int minDenseTextChars) {
            this.minDenseTextChars = minDenseTextChars;
        }

        public List<String> getWatermarkPatterns() {
            return watermarkPatterns;
        }

        public void setWatermarkPatterns(List<String> watermarkPatterns) {
            this.watermarkPatterns =
                    watermarkPatterns == null ? List.of() : List.copyOf(watermarkPatterns);
        }
    }
}
