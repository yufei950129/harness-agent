package com.harness.agent.service;

import com.harness.agent.service.ArtifactStorageService;
import io.minio.GetObjectResponse;
import java.io.InputStream;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import com.harness.agent.entity.KnowledgeDocumentEntity;
import com.harness.agent.knowledge.DocumentTextExtractor;
import com.harness.agent.knowledge.ScannedDocumentOcrService;
import com.harness.agent.knowledge.TextChunker;
import com.harness.agent.repository.MilvusKnowledgeStore;

/** 多副本安全的文档索引任务：先从数据库原子领取，再解析、向量化并写入 Milvus。 */
@Component
public class KnowledgeIndexWorker {

    /** Slf4j 日志器。 */
    private static final Logger log = LoggerFactory.getLogger(KnowledgeIndexWorker.class);
    /** 单文档允许的最大分块数。 */
    private static final int MAX_CHUNKS_PER_DOCUMENT = 5_000;

    /** 知识库管理服务。 */
    private final KnowledgeBaseService knowledgeBases;
    /** MinIO 对象存储服务。 */
    private final ArtifactStorageService storage;
    /** 文档文本提取器。 */
    private final DocumentTextExtractor extractor;
    /** 文本分块器。 */
    private final TextChunker chunker;
    /** 向量化服务。 */
    private final KnowledgeEmbeddingService embeddings;
    /** Milvus 向量存储。 */
    private final MilvusKnowledgeStore vectors;
    /** 扫描 PDF RapidOCR 服务。 */
    private final ScannedDocumentOcrService scannedOcr;

    /** 注入索引流水线依赖。 */
    @Autowired
    public KnowledgeIndexWorker(
            KnowledgeBaseService knowledgeBases,
            ArtifactStorageService storage,
            DocumentTextExtractor extractor,
            TextChunker chunker,
            KnowledgeEmbeddingService embeddings,
            MilvusKnowledgeStore vectors,
            ScannedDocumentOcrService scannedOcr) {
        this.knowledgeBases = knowledgeBases;
        this.storage = storage;
        this.extractor = extractor;
        this.chunker = chunker;
        this.embeddings = embeddings;
        this.vectors = vectors;
        this.scannedOcr = scannedOcr;
    }

    /** 兼容不启用 OCR 的手工构造与单元测试。 */
    public KnowledgeIndexWorker(
            KnowledgeBaseService knowledgeBases,
            ArtifactStorageService storage,
            DocumentTextExtractor extractor,
            TextChunker chunker,
            KnowledgeEmbeddingService embeddings,
            MilvusKnowledgeStore vectors) {
        this(knowledgeBases, storage, extractor, chunker, embeddings, vectors, null);
    }

    /** 轮询领取待处理文档并执行索引。 */
    @Scheduled(
            fixedDelayString = "${rag.index.poll-millis:2000}",
            initialDelayString = "${rag.index.initial-delay-millis:3000}")
    public void processNext() {
        Long documentId;
        try {
            documentId = knowledgeBases.claimNextPending();
        } catch (RuntimeException error) {
            log.warn("领取知识库索引任务失败：{}", safeMessage(error));
            return;
        }
        if (documentId == null) return;

        KnowledgeDocumentEntity document;
        try {
            document = knowledgeBases.getForIndexing(documentId);
            index(document);
        } catch (Exception error) {
            String message = safeMessage(error);
            log.warn("知识库文档索引失败，document={}: {}", documentId, message);
            try {
                knowledgeBases.markFailed(documentId, message);
            } catch (Exception markError) {
                log.error(
                        "记录知识库文档失败状态时出错，document={}: {}",
                        documentId,
                        safeMessage(markError));
            }
        }
    }

    /** 定期把超时停留在处理中的文档重新排队。 */
    @Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public void recoverStaleDocuments() {
        try {
            int recovered = knowledgeBases.recoverStaleProcessing(Duration.ofMinutes(15));
            if (recovered > 0) {
                log.warn("已重新排队 {} 个超时的知识库文档", recovered);
            }
        } catch (RuntimeException error) {
            log.warn("恢复超时知识库文档失败：{}", safeMessage(error));
        }
    }

    /** 解析、切分、向量化并替换文档向量。 */
    private void index(KnowledgeDocumentEntity document) throws Exception {
        String text = extractText(document);
        List<String> chunks = chunker.split(text);
        if (chunks.isEmpty()) {
            throw new IllegalArgumentException("文档切分后没有有效文本");
        }
        if (chunks.size() > MAX_CHUNKS_PER_DOCUMENT) {
            throw new IllegalArgumentException(
                    "文档内容过多，切分后超过 "
                            + MAX_CHUNKS_PER_DOCUMENT
                            + " 个片段，请拆分后上传");
        }
        List<float[]> vectors = embeddings.embed(chunks);
        this.vectors.replaceDocument(
                document.getKnowledgeBaseId(),
                document.getId().toString(),
                document.getOwnerName(),
                document.getName(),
                chunks,
                vectors);
        boolean current =
                knowledgeBases.markReadyIfContentVersion(
                        document.getId(), document.getSha256(), chunks.size());
        if (!current) {
            log.info(
                    "文档在索引期间已更新，丢弃旧解析结果并等待重新索引：document={}",
                    document.getId());
            return;
        }
        log.info(
                "知识库文档索引完成：document={} kb={} chunks={}",
                document.getId(),
                document.getKnowledgeBaseId(),
                chunks.size());
    }

    /** 普通文件读取内嵌文本；扫描 PDF 或只有水印的 PDF 自动切换 RapidOCR。 */
    private String extractText(KnowledgeDocumentEntity document) {
        String extractedText = null;
        IllegalArgumentException extractionFailure = null;
        try (GetObjectResponse object = storage.open(document.getObjectKey());
                InputStream input = object) {
            extractedText = extractor.extract(input, document.getName()).text();
        } catch (IllegalArgumentException error) {
            extractionFailure = error;
        } catch (Exception error) {
            throw new IllegalArgumentException("读取文档内容失败：" + safeMessage(error), error);
        }

        boolean pdf =
                scannedOcr != null
                        && scannedOcr.isPdf(document.getName(), document.getMimeType());
        if (pdf && scannedOcr.requiresOcr(extractedText, document.getName(), document.getMimeType())) {
            return recognizeScannedPdf(document, extractedText);
        }
        if (extractionFailure != null) throw extractionFailure;
        String cleaned = pdf ? scannedOcr.cleanText(extractedText) : extractedText;
        if (cleaned == null || cleaned.isBlank()) {
            throw new IllegalArgumentException("文档中没有可提取的文字内容");
        }
        return cleaned;
    }

    private String recognizeScannedPdf(KnowledgeDocumentEntity document, String extractedText) {
        String fallback = extractedText == null ? "" : scannedOcr.cleanText(extractedText);
        int fallbackMeaningful = scannedOcr.meaningfulLength(fallback);
        if (!scannedOcr.isEnabled()) {
            if (fallbackMeaningful >= scannedOcr.minimumTextChars()) return fallback;
            throw new IllegalArgumentException("扫描 PDF 需要 RapidOCR 识别，请启用并配置 OCR 服务");
        }
        try {
            ScannedDocumentOcrService.OcrResult result = scannedOcr.recognizeDocument(document);
            String recognized = scannedOcr.cleanText(result.text());
            int meaning = scannedOcr.meaningfulLength(recognized);
            if (meaning < scannedOcr.minimumRecognizedChars()) {
                throw new IllegalArgumentException(
                        "RapidOCR 未识别到有效正文（识别结果 " + meaning + " 字）");
            }
            log.info(
                    "扫描 PDF 已使用 RapidOCR 识别：document={} pages={} chars={}",
                    document.getId(),
                    result.pageCount(),
                    meaning);
            return recognized;
        } catch (RuntimeException error) {
            // 已有较长正文时允许回退 Tika；仅为水印或空白时必须报错，避免再次写入无效水印片段。
            if (fallbackMeaningful >= scannedOcr.minimumTextChars()) {
                log.warn(
                        "RapidOCR 不可用，保留 PDF 内嵌正文：document={} error={}",
                        document.getId(),
                        safeMessage(error));
                return fallback;
            }
            throw new IllegalArgumentException(
                    "扫描 PDF OCR 识别失败：" + safeMessage(error), error);
        }
    }

    /** 提取异常摘要信息。 */
    private static String safeMessage(Exception error) {
        String message = error.getMessage();
        if (message == null || message.isBlank()) return error.getClass().getSimpleName();
        return message.length() > 800 ? message.substring(0, 800) : message;
    }
}

