# RapidOCR Java/JNI 扫描件识别

知识库索引使用 RapidOCR 官方 Java 绑定 `rapidocrlite-java-5.0.0a18.jar`，直接在当前 JVM 内加载 Linux/Windows 原生库执行推理，不启动 Python 服务。

## 模型与依赖

- Java 绑定：[RapidAI/RapidOCRLite Java README](https://github.com/RapidAI/RapidOCRLite/blob/main/java/README.md)
- JAR：`harness-server/lib/rapidocrlite-java-5.0.0a18.jar`
- 检测模型：`PP-OCRv6_det_small.onnx`
- 识别模型：`PP-OCRv6_rec_small.onnx`
- 字典：`ppocrv6_dict.txt`
- 模型来源：[RapidAI/RapidOCR v3.10.0](https://www.modelscope.cn/models/RapidAI/RapidOCR)

模型文件打包在 `harness-server/src/main/resources/ocr/rapidocr/`，首次使用时释放到临时目录并由 JNI 加载，应用退出时释放原生引擎并清理临时模型。

## 索引流程

1. Tika 提取文件内嵌文字。
2. 普通文档直接分块；PDF 文本为空、过短或去除扫描水印后不足阈值时进入 OCR。
3. PDFBox 按配置 DPI 逐页渲染。
4. `RapidOcr.forPPOCR(...)` 对每页执行检测和识别，过滤低置信度文本行。
5. 清理“扫描全能王”等页面水印，验证有效字数后重新分块并写入 Milvus。
6. OCR 失败且原 PDF 只有水印时，文档标记为失败并显示具体原因，不再写入无效水印片段。

## 配置

```yaml
rag:
  ocr:
    enabled: ${RAG_OCR_ENABLED:true}
    model-dir: ${RAG_OCR_MODEL_DIR:}
    render-dpi: ${RAG_OCR_RENDER_DPI:200}
    max-pages: ${RAG_OCR_MAX_PAGES:80}
    min-confidence: ${RAG_OCR_MIN_CONFIDENCE:0.45}
    min-text-chars: 120
    min-recognized-chars: 20
```

`model-dir` 留空时使用 JAR 内置模型；如需替换模型，可指向包含上述三个文件的目录。

## 重新索引

知识库文档操作增加“重新索引”，后端接口：

```text
POST /api/knowledge-bases/{knowledgeBaseId}/documents/reindex/{documentId}
```

使用独立权限 `knowledge:reindex`。重新索引会删除旧向量并将文档重新置为待处理状态，由现有索引 Worker 使用 RapidOCR 重新解析。
