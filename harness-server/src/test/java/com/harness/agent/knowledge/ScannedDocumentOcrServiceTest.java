package com.harness.agent.knowledge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.harness.agent.config.RagProperties;
import com.harness.agent.service.ArtifactStorageService;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScannedDocumentOcrServiceTest {

    @TempDir Path temp;

    @Test
    void detectsWatermarkOnlyPdfAndCleansDuplicateWatermarks() {
        ScannedDocumentOcrService service =
                new ScannedDocumentOcrService(
                        mock(ArtifactStorageService.class),
                        mock(RapidOcrEngine.class),
                        new RagProperties());
        String extracted = "由 扫描全能王 扫描创建\n" + "由 扫描全能王 扫描创建\n".repeat(5);

        assertTrue(service.containsWatermark(extracted));
        assertEquals("", service.cleanText(extracted));
        assertTrue(service.requiresOcr(extracted, "公开材料.pdf", "application/pdf"));
    }

    @Test
    void normalPdfWithSubstantialTextDoesNotRequireOcr() {
        ScannedDocumentOcrService service =
                new ScannedDocumentOcrService(
                        mock(ArtifactStorageService.class),
                        mock(RapidOcrEngine.class),
                        new RagProperties());
        String text =
                "上海市杨浦区人民法院刑事判决书。被告人通过虚开增值税专用发票骗取税款，"
                        + "经审理查明事实清楚，证据确实充分，依法判处相应刑罚。";

        assertFalse(service.containsWatermark(text));
        assertFalse(service.requiresOcr(text, "判决书.pdf", "application/pdf"));
    }

    @Test
    void rendersEachPdfPageAndRecognizesWithJavaEngine() throws Exception {
        Path pdfFile = temp.resolve("scanned.pdf");
        try (PDDocument document = new PDDocument()) {
            document.addPage(new PDPage());
            document.addPage(new PDPage());
            document.save(pdfFile.toFile());
        }
        RapidOcrEngine engine = mock(RapidOcrEngine.class);
        when(engine.recognize(any(BufferedImage.class)))
                .thenReturn(
                        List.of(
                                new RapidOcrEngine.OcrLine("第二行", 0.98f, 10, 50, 60, 16),
                                new RapidOcrEngine.OcrLine("第一行", 0.97f, 10, 10, 60, 16)),
                        List.of(new RapidOcrEngine.OcrLine("第二页正文", 0.96f, 8, 12, 80, 18)));
        ScannedDocumentOcrService service =
                new ScannedDocumentOcrService(
                        mock(ArtifactStorageService.class), engine, new RagProperties());

        ScannedDocumentOcrService.OcrResult result =
                service.recognize(Files.newInputStream(pdfFile), "扫描案卷.pdf");

        assertEquals(2, result.pageCount());
        assertEquals("第一行\n第二行\n\n第二页正文", result.text());
        verify(engine, times(2)).recognize(any(BufferedImage.class));
    }
}
