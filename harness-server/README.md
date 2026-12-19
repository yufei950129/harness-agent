# harness-server · Spring Boot 应用与 HTTP 接口

工程入口，负责把 SPI / kernel / plugins 组装成可运行的应用，并暴露 SSE 流式对话与轨迹接口。

## 核心类

| 类 | 作用 |
| --- | --- |
| `HarnessAgentApplication` | Spring Boot 启动类（`scanBasePackages = com.harness`） |
| `HarnessAutoConfiguration` | 装配配置：轨迹存储、中间件、`HarnessConfig`、`AgentFactory`、`HarnessAgent`、`HarnessService` |
| `HarnessProperties` / `DeepSeekProperties` | `harness.*` 与 `deepseek.*` 配置绑定 |
| `HarnessService` | 触发 `streamEvents` 并把事件写入轨迹日志 |
| `AgentController` | REST/SSE 接口 |

## HTTP 接口

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/agent/stream` | SSE 流式对话，body `{message, sessionId, userId}` |
| POST | `/api/sessions/create` | 创建新会话 |
| GET | `/api/sessions/list` | 列出当前用户会话 |
| GET | `/api/sessions/detail/{sessionId}` | 查询会话元数据 |
| DELETE | `/api/sessions/remove/{sessionId}` | 删除会话 |
| GET | `/api/trajectory/detail/{sessionId}` | 回放某会话轨迹 |
| POST | `/api/trajectory/fork/{sessionId}` | 分叉会话到新 id |
| GET | `/api/modes/list` | 列出四种运行模式 |
| GET | `/api/sessions/{sessionId}/files/list` | 列出当前用户会话工作区文件 |
| GET | `/api/sessions/{sessionId}/artifacts/content/{artifactId}` | 鉴权后读取 MinIO 产物 |
| GET | `/api/sessions/{sessionId}/artifacts/download/{artifactId}` | 鉴权后下载 MinIO 产物 |
| GET | `/api/sessions/{sessionId}/artifacts/preview/{artifactId}` | PDF 直出、Office 转 PDF 后流式预览 |

## 知识库与 Milvus

知识库按登录用户隔离，原文件保存在 MinIO，解析状态保存在 PostgreSQL，切片向量写入 Milvus `v3.0.7`。

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| GET | `/api/knowledge-bases/list` | 当前用户的知识库 |
| POST | `/api/knowledge-bases/add` | 新建知识库 |
| DELETE | `/api/knowledge-bases/remove/{id}` | 删除知识库、文档与向量 |
| GET | `/api/knowledge-bases/documents/list` | 分页查询全部知识库文档，可按 `knowledgeBaseId`、`q` 筛选 |
| GET | `/api/knowledge-bases/{id}/documents/list` | 文档处理状态 |
| POST | `/api/knowledge-bases/{id}/documents/add` | 上传文档（multipart，字段 `file`） |
| DELETE | `/api/knowledge-bases/{id}/documents/remove/{documentId}` | 删除文档与向量 |
| GET | `/api/knowledge-bases/{id}/documents/content/{documentId}` | 鉴权读取原文档 |
| GET | `/api/knowledge-bases/{id}/documents/preview/{documentId}` | PDF 直出、Office 转 PDF 预览 |
| GET | `/api/knowledge-bases/{id}/documents/download/{documentId}` | 下载原文档 |
| GET | `/api/knowledge-bases/{id}/documents/chunks/{documentId}` | 查看写入 Milvus 的文档片段 |
| PUT | `/api/knowledge-bases/{id}/documents/enabled/{documentId}` | 启用或禁用文档；只有启用文档参与聊天检索 |

`POST /api/agent/stream` 新增可选字段 `knowledgeBaseId`。字段为空时不执行任何知识库检索；
传入时先校验知识库归属，再从 Milvus 检索 Top K 片段并作为内部参考资料注入 Agent。

文档索引由数据库任务队列驱动，多副本通过原子状态更新抢占任务；节点异常后超过 15 分钟的
`PROCESSING` 文档会自动重新排队。

向量化默认使用无需外部密钥的离线哈希向量（`RAG_EMBEDDING_PROVIDER=local`）；
配置有效的 `DASHSCOPE_API_KEY` 后可设置 `RAG_EMBEDDING_PROVIDER=dashscope`，
切换到 DashScope `text-embedding-v3` 语义向量。

## 运行

```bash
# 命令行（需联网拉取构建插件，或用 IDE 运行）
mvn -pl harness-server -am spring-boot:run
```

前端开发时由 Vite 把 `/api` 代理到本服务 `localhost:8080`。
