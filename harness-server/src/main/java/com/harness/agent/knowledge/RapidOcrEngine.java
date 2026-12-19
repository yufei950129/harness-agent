package com.harness.agent.knowledge;

import ai.rapidocr.lite.RapidOcr;
import ai.rapidocr.lite.TextLine;
import com.harness.agent.config.RagProperties;
import jakarta.annotation.PreDestroy;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** RapidOCR Java/JNI 引擎；直接在当前 JVM 内加载 PP-OCRv6 模型，不依赖 Python 服务。 */
@Component
public class RapidOcrEngine {

    private static final Logger log = LoggerFactory.getLogger(RapidOcrEngine.class);
    private static final String DET_FILE = "PP-OCRv6_det_small.onnx";
    private static final String REC_FILE = "PP-OCRv6_rec_small.onnx";
    private static final String DICT_FILE = "ppocrv6_dict.txt";
    private static final String BUNDLED_PREFIX = "ocr/rapidocr/";

    private final RagProperties properties;
    private final Object lifecycleLock = new Object();
    private volatile RapidOcr engine;
    private Path extractedModelDir;

    public RapidOcrEngine(RagProperties properties) {
        this.properties = properties;
    }

    /** 对单页图片执行 OCR，过滤低置信度结果并返回行文本和坐标。 */
    public List<OcrLine> recognize(BufferedImage image) {
        RapidOcr current = requireEngine();
        try {
            List<TextLine> source = current.recognize(image);
            float minimum = properties.getOcr().getMinConfidence();
            List<OcrLine> result = new ArrayList<>();
            for (TextLine line : source) {
                if (line == null || line.text() == null || line.text().isBlank()) continue;
                if (line.confidence() < minimum) continue;
                result.add(
                        new OcrLine(
                                line.text(),
                                line.confidence(),
                                line.bboxX(),
                                line.bboxY(),
                                line.bboxW(),
                                line.bboxH()));
            }
            return result;
        } catch (RuntimeException error) {
            String nativeError = RapidOcr.lastError();
            throw new IllegalStateException(
                    "RapidOCR Java 推理失败："
                            + (nativeError == null || nativeError.isBlank()
                                    ? error.getMessage()
                                    : nativeError),
                    error);
        }
    }

    private RapidOcr requireEngine() {
        RapidOcr current = engine;
        if (current != null) return current;
        synchronized (lifecycleLock) {
            if (engine == null) {
                ModelPaths models = resolveModels();
                try {
                    engine =
                            RapidOcr.forPPOCR(
                                    models.detector().toString(),
                                    models.recognizer().toString(),
                                    models.dictionary().toString());
                    log.info(
                            "RapidOCR Java 引擎已加载：cpu={}, det={}, rec={}",
                            RapidOcr.cpuInfo(),
                            models.detector().getFileName(),
                            models.recognizer().getFileName());
                } catch (RuntimeException error) {
                    String detail = RapidOcr.lastError();
                    throw new IllegalStateException(
                            "加载 RapidOCR Java 引擎失败："
                                    + (detail == null || detail.isBlank()
                                            ? error.getMessage()
                                            : detail),
                            error);
                }
            }
            return engine;
        }
    }

    private ModelPaths resolveModels() {
        String configured = properties.getOcr().getModelDir();
        if (configured != null && !configured.isBlank()) {
            Path dir = Path.of(configured.trim()).toAbsolutePath().normalize();
            ModelPaths models =
                    new ModelPaths(
                            dir.resolve(DET_FILE), dir.resolve(REC_FILE), dir.resolve(DICT_FILE));
            validateModels(models);
            return models;
        }
        try {
            if (extractedModelDir == null) {
                Path dir = Files.createTempDirectory("harness-rapidocr-model-");
                extractedModelDir = dir;
                copyResource(DET_FILE, dir.resolve(DET_FILE));
                copyResource(REC_FILE, dir.resolve(REC_FILE));
                copyResource(DICT_FILE, dir.resolve(DICT_FILE));
            }
            ModelPaths models =
                    new ModelPaths(
                            extractedModelDir.resolve(DET_FILE),
                            extractedModelDir.resolve(REC_FILE),
                            extractedModelDir.resolve(DICT_FILE));
            validateModels(models);
            return models;
        } catch (Exception error) {
            throw new IllegalStateException("释放内置 RapidOCR 模型失败：" + error.getMessage(), error);
        }
    }

    private static void copyResource(String name, Path target) throws Exception {
        ClassPathResource resource = new ClassPathResource(BUNDLED_PREFIX + name);
        if (!resource.exists()) {
            throw new IllegalStateException("缺少内置 RapidOCR 模型：" + BUNDLED_PREFIX + name);
        }
        try (InputStream input = resource.getInputStream()) {
            Files.copy(input, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void validateModels(ModelPaths models) {
        for (Path path : List.of(models.detector(), models.recognizer(), models.dictionary())) {
            if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
                throw new IllegalStateException("RapidOCR 模型文件不存在或不可读：" + path);
            }
        }
    }

    public boolean isLoaded() {
        return engine != null;
    }

    @PreDestroy
    public void close() {
        synchronized (lifecycleLock) {
            if (engine != null) {
                try {
                    engine.close();
                } catch (RuntimeException error) {
                    log.warn("关闭 RapidOCR Java 引擎失败：{}", error.getMessage());
                }
                engine = null;
            }
            if (extractedModelDir != null) {
                for (String name : List.of(DET_FILE, REC_FILE, DICT_FILE)) {
                    try {
                        Files.deleteIfExists(extractedModelDir.resolve(name));
                    } catch (Exception ignored) {
                        // 临时模型清理失败不影响退出。
                    }
                }
                try {
                    Files.deleteIfExists(extractedModelDir);
                } catch (Exception ignored) {
                    // 目录非空时保留临时目录。
                }
                extractedModelDir = null;
            }
        }
    }

    private record ModelPaths(Path detector, Path recognizer, Path dictionary) {}

    public record OcrLine(
            String text, float confidence, int x, int y, int width, int height) {}
}
