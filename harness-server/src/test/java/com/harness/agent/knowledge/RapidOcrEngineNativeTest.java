package com.harness.agent.knowledge;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.harness.agent.config.RagProperties;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** 手动运行的真实 JNI 冒烟测试：-Drapidocr.native.test=true。 */
@EnabledIfSystemProperty(named = "rapidocr.native.test", matches = "true")
class RapidOcrEngineNativeTest {

    @Test
    void recognizesTextUsingBundledNativeLibrariesAndModels() {
        BufferedImage image = new BufferedImage(1400, 320, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.setColor(Color.BLACK);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 64));
            graphics.drawString("RAPID OCR 2026", 48, 180);
        } finally {
            graphics.dispose();
        }
        RapidOcrEngine engine = new RapidOcrEngine(new RagProperties());
        try {
            List<RapidOcrEngine.OcrLine> lines = engine.recognize(image);
            String text = lines.stream().map(RapidOcrEngine.OcrLine::text).reduce("", (a, b) -> a + b);
            assertFalse(lines.isEmpty(), "RapidOCR 应识别出测试文字");
            assertTrue(text.replace(" ", "").contains("2026"), "识别结果应包含 2026：" + text);
        } finally {
            engine.close();
        }
    }

    @Test
    void recognizesConfiguredSamplePdfWhenProvided() throws Exception {
        String sample = System.getProperty("rapidocr.sample.pdf", "");
        if (sample.isBlank() || !Files.isRegularFile(Path.of(sample))) return;
        RagProperties properties = new RagProperties();
        RapidOcrEngine engine = new RapidOcrEngine(properties);
        try {
            ScannedDocumentOcrService service =
                    new ScannedDocumentOcrService(
                            org.mockito.Mockito.mock(
                                    com.harness.agent.service.ArtifactStorageService.class),
                            engine,
                            properties);
            try (var input = Files.newInputStream(Path.of(sample))) {
                ScannedDocumentOcrService.OcrResult result = service.recognize(input, "sample.pdf");
                String cleaned = service.cleanText(result.text());
                System.out.println(
                        "RAPIDOCR_SAMPLE_PREVIEW="
                                + cleaned.substring(0, Math.min(500, cleaned.length())));
                assertTrue(service.meaningfulLength(cleaned) > 100, "应识别出扫描正文");
                assertFalse(service.containsWatermark(cleaned));
            }
        } finally {
            engine.close();
        }
    }
}
