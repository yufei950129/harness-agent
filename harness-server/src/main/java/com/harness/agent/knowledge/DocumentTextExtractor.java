package com.harness.agent.knowledge;

import com.harness.agent.config.RagProperties;
import java.io.InputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;
import org.springframework.stereotype.Component;

/** 使用 Apache Tika 从 PDF、Office、文本等文件中提取纯文本。 */
@Component
public class DocumentTextExtractor {

    /** RAG 配置。 */
    private final RagProperties properties;

    /** 注入 RAG 配置。 */
    public DocumentTextExtractor(RagProperties properties) {
        this.properties = properties;
    }

    /** 提取结果：纯文本与识别到的 MIME 类型。 */
    public record ExtractedDocument(String text, String detectedMimeType) {}

    /** 使用 Tika 提取文档纯文本。 */
    public ExtractedDocument extract(InputStream input, String fileName) {
        int limit = Math.max(50_000, properties.getChunk().getMaxExtractedChars());
        BodyContentHandler handler = new BodyContentHandler(limit);
        Metadata metadata = new Metadata();
        metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, fileName);
        try {
            new AutoDetectParser().parse(input, handler, metadata, new ParseContext());
            String text = normalize(handler.toString());
            if (text.isBlank()) {
                throw new IllegalArgumentException("文档中没有可提取的文字内容");
            }
            return new ExtractedDocument(text, metadata.get(Metadata.CONTENT_TYPE));
        } catch (IllegalArgumentException error) {
            throw error;
        } catch (Exception error) {
            throw new IllegalArgumentException(
                    "文档解析失败：" + safeMessage(error), error);
        }
    }

    /** 归一化换行、空白与空段落。 */
    private static String normalize(String text) {
        if (text == null) return "";
        return text.replace("\r\n", "\n")
                .replace('\r', '\n')
                .replace('\u0000', ' ')
                .replaceAll("[\\t\\u000B\\f]+", " ")
                .replaceAll("[ ]{2,}", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    /** 提取异常摘要信息。 */
    private static String safeMessage(Exception error) {
        String message = error.getMessage();
        if (message == null || message.isBlank()) return "文件格式无法识别";
        return message.length() > 400 ? message.substring(0, 400) : message;
    }
}
