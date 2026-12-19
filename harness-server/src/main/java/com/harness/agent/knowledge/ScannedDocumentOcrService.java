package com.harness.agent.knowledge;

import com.harness.agent.config.RagProperties;
import com.harness.agent.entity.KnowledgeDocumentEntity;
import com.harness.agent.service.ArtifactStorageService;
import io.minio.GetObjectResponse;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** 使用 JVM 内置 RapidOCR Java/JNI 引擎识别扫描 PDF，并清理扫描水印与无效文本。 */
@Component
public class ScannedDocumentOcrService {

    private static final Logger log = LoggerFactory.getLogger(ScannedDocumentOcrService.class);

    private final ArtifactStorageService storage;
    private final RapidOcrEngine engine;
    private final RagProperties properties;
    private volatile List<Pattern> watermarkPatterns;

    public ScannedDocumentOcrService(
            ArtifactStorageService storage,
            RapidOcrEngine engine,
            RagProperties properties) {
        this.storage = storage;
        this.engine = engine;
        this.properties = properties;
    }

    public boolean isEnabled() {
        return properties.getOcr().isEnabled();
    }

    public int minimumTextChars() {
        return Math.max(1, properties.getOcr().getMinTextChars());
    }

    public int minimumRecognizedChars() {
        return Math.max(1, properties.getOcr().getMinRecognizedChars());
    }

    public boolean isPdf(String fileName, String mimeType) {
        String lowerName = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        String lowerMime = mimeType == null ? "" : mimeType.toLowerCase(Locale.ROOT);
        return lowerName.endsWith(".pdf")
                || lowerMime.startsWith("application/pdf")
                || lowerMime.startsWith("application/x-pdf");
    }

    public boolean containsWatermark(String text) {
        if (text == null || text.isBlank()) return false;
        for (String line : text.split("\\R")) {
            String value = line.trim();
            if (!value.isEmpty() && matchesWatermark(value)) return true;
        }
        return false;
    }

    /** 删除扫描全能王等水印行并归一化空白，不删除正文中的普通句子。 */
    public String cleanText(String text) {
        if (text == null || text.isBlank()) return "";
        List<String> lines = new ArrayList<>();
        for (String raw : text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1)) {
            String line = raw.replace('\u0000', ' ').replaceAll("[ \\t\\u000B\\f]+", " ").trim();
            if (line.isEmpty() || matchesWatermark(line)) continue;
            lines.add(line);
        }
        return String.join("\n", lines).replaceAll("\\n{3,}", "\n\n").trim();
    }

    public int meaningfulLength(String text) {
        if (text == null || text.isBlank()) return 0;
        return text.replaceAll("\\s+", "").length();
    }

    /** 仅对扫描 PDF、无文本 PDF 或只剩水印的 PDF 触发 OCR。 */
    public boolean requiresOcr(String extractedText, String fileName, String mimeType) {
        if (!isPdf(fileName, mimeType)) return false;
        if (extractedText == null || extractedText.isBlank()) return true;
        String cleaned = cleanText(extractedText);
        int meaning = meaningfulLength(cleaned);
        if (containsWatermark(extractedText)) {
            return meaning < minimumTextChars();
        }
        return meaning < Math.max(1, properties.getOcr().getMinDenseTextChars());
    }

    /** 从 MinIO 读取原 PDF，并用 JVM 内置 RapidOCR 逐页识别。 */
    public OcrResult recognizeDocument(KnowledgeDocumentEntity document) {
        Path temp = null;
        try {
            temp = Files.createTempFile("harness-kb-ocr-", ".pdf");
            try (GetObjectResponse object = storage.open(document.getObjectKey())) {
                Files.copy(object, temp, StandardCopyOption.REPLACE_EXISTING);
            }
            return recognizePdf(temp, document.getName());
        } catch (IllegalStateException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException("读取待 OCR 文档失败：" + safeMessage(error), error);
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (Exception ignored) {
                    // 临时文件清理失败不影响识别结果。
                }
            }
        }
    }

    /** 流式入口；调用方负责关闭 input。 */
    public OcrResult recognize(InputStream input, String fileName) {
        if (!properties.getOcr().isEnabled()) {
            throw new IllegalStateException("RapidOCR Java 扫描件识别未启用");
        }
        Path temp = null;
        try {
            temp = Files.createTempFile("harness-kb-ocr-request-", ".pdf");
            Files.copy(input, temp, StandardCopyOption.REPLACE_EXISTING);
            return recognizePdf(temp, fileName);
        } catch (IllegalStateException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException("RapidOCR 文档读取失败：" + safeMessage(error), error);
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (Exception ignored) {
                    // 临时文件清理失败不影响识别结果。
                }
            }
        }
    }

    private OcrResult recognizePdf(Path pdfFile, String fileName) {
        if (!properties.getOcr().isEnabled()) {
            throw new IllegalStateException("RapidOCR Java 扫描件识别未启用");
        }
        long started = System.nanoTime();
        int dpi = Math.max(100, Math.min(400, properties.getOcr().getRenderDpi()));
        int pageLimit = Math.max(1, properties.getOcr().getMaxPages());
        try (PDDocument pdf = Loader.loadPDF(pdfFile.toFile())) {
            int pageCount = pdf.getNumberOfPages();
            if (pageCount <= 0) {
                throw new IllegalArgumentException("PDF 没有可识别页面");
            }
            if (pageCount > pageLimit) {
                throw new IllegalArgumentException(
                        "PDF 共 " + pageCount + " 页，超过 OCR 上限 " + pageLimit + " 页");
            }
            PDFRenderer renderer = new PDFRenderer(pdf);
            List<String> pages = new ArrayList<>();
            for (int index = 0; index < pageCount; index += 1) {
                BufferedImage image = renderer.renderImageWithDPI(index, dpi);
                try {
                    List<RapidOcrEngine.OcrLine> lines = new ArrayList<>(engine.recognize(image));
                    lines.sort(
                            Comparator.comparingInt(RapidOcrEngine.OcrLine::y)
                                    .thenComparingInt(RapidOcrEngine.OcrLine::x));
                    StringBuilder pageText = new StringBuilder();
                    for (RapidOcrEngine.OcrLine line : lines) {
                        if (line.text() == null || line.text().isBlank()) continue;
                        if (pageText.length() > 0) pageText.append('\n');
                        pageText.append(line.text().trim());
                    }
                    pages.add(pageText.toString());
                } finally {
                    image.flush();
                }
            }
            String text = String.join("\n\n", pages.stream().filter(value -> !value.isBlank()).toList());
            double elapsed = (System.nanoTime() - started) / 1_000_000_000.0;
            log.info(
                    "RapidOCR Java 识别完成：file={}, pages={}, chars={}, elapsed={}s",
                    fileName,
                    pageCount,
                    meaningfulLength(text),
                    String.format(Locale.ROOT, "%.2f", elapsed));
            return new OcrResult(text, pageCount, elapsed);
        } catch (IllegalArgumentException | IllegalStateException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalStateException("RapidOCR Java 识别 PDF 失败：" + safeMessage(error), error);
        }
    }

    private boolean matchesWatermark(String value) {
        for (Pattern pattern : watermarkPatterns()) {
            if (pattern.matcher(value).matches()) return true;
        }
        return false;
    }

    private List<Pattern> watermarkPatterns() {
        List<Pattern> cached = watermarkPatterns;
        if (cached != null) return cached;
        synchronized (this) {
            if (watermarkPatterns == null) {
                List<Pattern> compiled = new ArrayList<>();
                for (String expression : properties.getOcr().getWatermarkPatterns()) {
                    if (expression == null || expression.isBlank()) continue;
                    try {
                        compiled.add(
                                Pattern.compile(
                                        expression,
                                        Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
                    } catch (Exception error) {
                        log.warn("忽略无效 OCR 水印规则 {}：{}", expression, error.getMessage());
                    }
                }
                watermarkPatterns = List.copyOf(compiled);
            }
            return watermarkPatterns;
        }
    }

    private static String safeMessage(Exception error) {
        String message = error.getMessage();
        if (message == null || message.isBlank()) return error.getClass().getSimpleName();
        return message.length() > 400 ? message.substring(0, 400) : message;
    }

    public record OcrResult(String text, int pageCount, double elapsedSeconds) {}
}
