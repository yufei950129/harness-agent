package com.harness.agent.knowledge;

import com.harness.agent.config.RagProperties;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** 按段落/句子边界切分文本，并保留少量重叠上下文。 */
@Component
public class TextChunker {

    /** RAG 配置。 */
    private final RagProperties properties;

    /** 注入 RAG 配置。 */
    public TextChunker(RagProperties properties) {
        this.properties = properties;
    }

    /** 按边界切分文本并保留重叠上下文。 */
    public List<String> split(String text) {
        String source = text == null ? "" : text.trim();
        if (source.isEmpty()) return List.of();

        int size = Math.max(120, properties.getChunk().getSize());
        int overlap = Math.min(
                Math.max(0, properties.getChunk().getOverlap()), Math.max(0, size / 3));
        List<String> chunks = new ArrayList<>();
        int start = 0;
        while (start < source.length()) {
            int hardEnd = Math.min(source.length(), start + size);
            int end = hardEnd;
            if (hardEnd < source.length()) {
                int floor = start + Math.max(40, size / 2);
                for (int i = hardEnd; i > floor; i -= 1) {
                    char current = source.charAt(i - 1);
                    if (isBoundary(current)) {
                        end = i;
                        break;
                    }
                }
            }
            String chunk = source.substring(start, end).trim();
            if (!chunk.isEmpty()) chunks.add(chunk);
            if (end >= source.length()) break;
            int next = Math.max(start + 1, end - overlap);
            while (next < end && Character.isLowSurrogate(source.charAt(next))) {
                next += 1;
            }
            start = next;
        }
        return chunks;
    }

    /** 判断字符是否为句子或段落边界。 */
    private static boolean isBoundary(char value) {
        return value == '\n'
                || value == '。'
                || value == '！'
                || value == '？'
                || value == '；'
                || value == '!'
                || value == '?'
                || value == ';'
                || value == '.';
    }
}
