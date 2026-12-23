# 肥鱼智能体 v2.0（HarnessAgent）

基于 **AgentScope Java** 构建的一站式 AI 智能体平台，将多模型对话、工具执行、Docker 沙箱、MCP、Skills、知识库 RAG、Office 在线编辑、私有语音识别、文档管理和企业级权限体系整合在一个项目中。

项目采用前后端分离架构：后端使用 Spring Boot 3.5 + AgentScope Java，桌面前端使用 Vue 3 + TypeScript + Element Plus，移动端 H5 位于 `h5-app/`；生产环境通过 Docker Compose 编排 PostgreSQL、Redis、MinIO、Milvus、Collabora Online、Fun-ASR-Nano 与 Nginx。

## 功能特性
## 测试环境
- 桌面端：https://123.206.126.189/
- 手机端h5:https://123.206.126.189/h5/login
- 测试账号 ceshi123 ceshi321
### 智能对话与 Agent 执行

- **流式对话**：基于 SSE 输出思考过程、工具调用和最终回答，支持历史会话与轨迹查看。
- **Durable 持久化执行**：会话、Thread、Turn、事件、检查点和执行租约持久化到 PostgreSQL，支持断点恢复、取消、重试、检查点恢复与会话 Fork。
- **Agent 运行模式**：支持系统提示词、目标设定、计划模式、工作区权限、单轮最大迭代次数与上下文自动压缩。
- **自定义智能体**：可创建、测试和管理不同角色、提示词与模型参数的智能体。
- **迷你智能体**：内置“肥鱼”等动态伙伴，支持表情、说话/阅读动作、尺寸缩放与语音输入联动。

### 模型接入

- 在「运维管理 → 模型配置」统一维护全局模型，所有对话使用同一份配置。
- 支持 **OpenAI、Anthropic、Ollama** 三种接口兼容方，可填写自定义服务地址、模型名和 API Key。
- 支持配置独立上下文压缩模型，OpenAI 兼容接口可接入自部署模型服务。
- 模型请求包含超时、重试、流式响应和 OpenAI 标准 `tool_calls` 解析。

### 工具、MCP 与 Skills

- **MCP**：支持配置 Streamable HTTP MCP 服务，可在请求头中附加自定义鉴权参数，支持连接测试、启停与默认工具选择。
- **Skills**：支持内置 Skill、Git 仓库 Skill、手工 Skill 的新增、编辑、启停、默认技能配置与作用域管理。
- **工具调用**：Agent 可调用文件读写、命令执行、代码运行、数据处理、产物生成等工具，并记录完整调用过程。
- **并行工具调用**：支持同一轮返回多个工具调用并按结果继续推理。

### Docker 沙箱与文件产物

- 使用 `harness-sandbox` 镜像为每个会话提供独立执行环境。
- 镜像内置 Python 3.12、Node.js 22、Git、PDF 工具、LibreOffice、FFmpeg、中文字体和常用数据处理库。
- 支持生成并预览 HTML、PDF、Office 文档、图片和视频文件。
- 生成产物保存到 MinIO，文件元数据、大小和 SHA-256 保存到 PostgreSQL，支持预览、下载与「保存至我的文档」。

### 知识库与 RAG

- 支持知识库创建、文档上传、启停、重建索引、片段查看、内容预览、下载和检索。
- 文档经 Apache Tika 提取文本，按可配置分块大小与重叠长度切分。
- 支持离线哈希向量与阿里云 DashScope 语义向量，向量写入 Milvus，问答结果附带可点击的引用文档和原文位置。
- 扫描件和文本过少的 PDF 自动进入 OCR 流程。
- 使用 **RapidOCR Java/JNI**（`rapidocrlite-java`）与 PP-OCRv6 模型在 JVM 内完成识别，无需部署 Python OCR 服务。
- 支持对 Office 可编辑文档在线修改，保存后自动更新文档内容与向量索引。

### 我的文档与 Office 在线编辑

- 「我的文档」支持本地上传、从智能体产物保存，列表分页、搜索、详情查看、下载与删除。
- 文档权限按列表、打开、下载、删除分别控制，不和菜单权限合并。
- 集成 **Collabora Online / LibreOffice Online**，支持在右侧直接打开和编辑 DOCX、XLSX、PPTX、ODT、ODS、ODP、RTF、CSV/TSV 等格式。
- 编辑器支持放大/全屏；保存时通过 WOPI 写回 MinIO 权威对象，并同步文件大小和校验值。
- WOPI Token 有短时有效期，编辑锁保存在 Redis，多后端副本可共享锁状态。

### 私有语音识别

- 集成阿里开源 **Fun-ASR-Nano**，通过 `services/fun-asr-nano` 提供私有语音转写服务。
- 浏览器录音后上传后端并转发到私有 ASR 服务，音频不经过第三方云接口。
- 支持实时分段转写、结果写回输入框，以及说出“发送”后自动提交。
- Fun-ASR-Nano 支持 CPU 或 GPU 运行，首次启动会下载并缓存约 1.66GB 权重。

### 3D 高斯泼溅实景空间

- 集成 World Labs **Spark** 浏览器端 3D 高斯泼溅渲染器，支持 PLY、SPZ、SPLAT、KSPLAT 场景。
- 运维管理支持上传、编辑、替换资源、草稿预览、发布/撤回和删除；3DGS 文件保存到 MinIO。
- 业务中心提供“3D实景空间”列表与查看页，支持旋转、缩放、平移、自动居中和全屏。
- 场景可绑定智能体和数字人配置，列表、查看、上传、编辑、发布、删除权限分别控制。
- 支持上传单段环绕视频，本机自动执行 FFmpeg 抽帧、COLMAP、gsplat 训练并生成 SPLAT 草稿场景；训练期间自动暂停并恢复实时数字人和语音识别。

### 定时任务与运维管理

- 支持定时任务新增、启停、删除和执行记录查询。
- 通过 PostgreSQL 执行租约协调多后端副本，避免任务重复执行。
- 运维管理包含模型配置、系统提示词、架构授权码、菜单、角色、用户、部门、登录设备和安全审计。
- 登录支持验证码、JWT 会话、Redis 在线会话和登录设备记录。
- RBAC 按菜单与按钮权限拆分，支持数据范围和前后端双重权限校验。

### 交互与界面

- 支持暗色与白色主题、分格布局、紧凑间距和代码/Markdown/SVG/HTML 渲染。
- 执行过程按思考、工具调用、命令输出分组展示；任务完成后自动折叠，仍可手动展开查看。
- 支持运行状态动效、迷你智能体交互、语音输入、全局搜索和移动端适配。
- 提供独立手机端 H5（`/h5/`），支持登录、会话列表、新建聊天、流式对话、思考与工具折叠、引用、附件、知识库、语音和产物查看。

## 系统架构

```mermaid
flowchart LR
    UI[Vue 3 Web 前端] --> NGINX[Nginx 反向代理]
    NGINX --> API[Spring Boot API / SSE]
    API --> AUTH[认证与 RBAC 权限]
    API --> DURABLE[Durable 会话与任务调度]
    API --> AGENT[AgentScope Harness 运行时]
    AGENT --> MODEL[OpenAI / Anthropic / Ollama]
    AGENT --> TOOLS[内置工具 / Skills / MCP]
    TOOLS --> SANDBOX[Docker 会话沙箱]
    API --> RAG[知识库 RAG 服务]
    RAG --> MILVUS[(Milvus 向量库)]
    RAG --> OCR[RapidOCR Java / JNI]
    API --> OFFICE[Collabora WOPI 在线编辑]
    OFFICE --> LOCK[(Redis 锁与会话)]
    API --> VOICE[Fun-ASR-Nano 私有语音服务]
    API --> PG[(PostgreSQL 业务与执行数据)]
    API --> REDIS[(Redis)]
    API --> MINIO[(MinIO 文档与产物)]
```

### 分层说明

| 层级 | 组成 | 职责 |
| --- | --- | --- |
| 接入层 | Nginx、Vue 3、SSE | 页面路由、静态资源、HTTPS 终止、API 与流式事件反向代理 |
| 控制层 | Spring Boot Controller、Spring Security | REST/SSE 接口、验证码登录、JWT、RBAC、数据范围与权限校验 |
| Agent 层 | `harness-kernel`、AgentScope | 装配系统提示词、模型、工具、Skills、MCP、沙箱、压缩策略和中间件 |
| 持久化执行层 | Durable Runtime、PostgreSQL、Redis | 会话/Turn 状态机、事件日志、检查点、租约、失败恢复与多副本协调 |
| 模型层 | `harness-plugins` | OpenAI、Anthropic、Ollama 模型适配与统一 HTTP 传输 |
| 工具执行层 | Toolkit、Docker Sandbox、MinIO | Shell、Python、Node、文件、文档/视频处理和产物持久化 |
| 知识与文档层 | Milvus、Tika、RapidOCR、Collabora | 文本抽取、OCR、分块、向量检索、引用和 Office 在线编辑 |
| 运维层 | 系统管理、模型配置、定时任务 | 用户/部门/角色/菜单、模型密钥、提示词、授权码、任务与设备管理 |

### 一次对话的执行链路

1. 浏览器通过 SSE 创建或继续会话，请求进入 Spring Boot 后端并写入 Durable Run。
2. Durable Runtime 领取执行租约，AgentScope 按当前模型、提示词、Skills、MCP 和权限构建 Agent。
3. 模型通过 OpenAI、Anthropic 或 Ollama 兼容接口返回思考、文本或结构化 `tool_calls`。
4. 工具调用在会话专属 Docker 沙箱或后端工具中执行，过程事件实时回传浏览器。
5. 生成文件写入 MinIO，元数据写入 PostgreSQL，前端可预览、下载、在线编辑或保存至「我的文档」。
6. 多轮工具调用完成后，最终回答、思考过程、步骤和 Token 用量写入轨迹，页面按分组合并展示。

## 项目结构

```text
HarnessAgent/
├── harness-spi/                 # 模型、工具、权限、轨迹等扩展接口
├── harness-kernel/              # AgentFactory、配置、中间件与运行时装配
├── harness-plugins/             # OpenAI/Anthropic/Ollama 模型提供方与插件
├── harness-server/              # Spring Boot 主服务、REST/SSE、持久化与业务模块
├── frontend/                    # Vue 3 + TypeScript 前端
├── h5-app/                      # 手机端自适应 H5 对话应用
├── services/fun-asr-nano/       # Fun-ASR-Nano 私有语音识别服务
├── docker/sandbox/              # Agent Docker 沙箱基础镜像
├── docs/                        # Collabora、OCR、语音与已知问题文档
├── scripts/                     # 数据表与模块重构辅助脚本
├── docker-compose.yml           # 生产形态基础设施编排
├── Dockerfile                   # 后端多阶段构建
├── Dockerfile.frontend          # 前端多阶段构建
├── .env.example                 # 环境变量模板
└── README-DEPLOY.md             # 分布式部署说明
```

### 核心模块说明

- **`harness-spi`**：定义 `ModelProvider`、`ToolProvider`、`PermissionPolicyProvider`、轨迹存储等扩展点，业务模块通过 SPI 解耦。
- **`harness-kernel`**：负责 `HarnessAgent` 装配、工具流水线、压缩配置、工作区权限、Skills 与 MCP 注入。
- **`harness-plugins`**：实现三类模型提供方，并统一使用 JDK HTTP Transport 处理请求超时与 Spring 生命周期。
- **`harness-server`**：包含认证授权、会话与消息、Durable 管理、我的文档、知识库、Collabora/WOPI、语音、定时任务和运维管理。
- **`frontend`**：包含对话、历史、轨迹、Durable、智能体、Skills、MCP、知识库、文档、语音及系统管理页面。

## 技术栈

| 分类 | 技术 |
| --- | --- |
| 后端 | Java 17、Spring Boot 3.5.0、Spring Security、Spring Data JPA、Reactor |
| Agent 框架 | AgentScope Java `2.1.0-beta2`、Harness、Durable Runtime |
| 前端 | Vue 3.5、TypeScript 5.7、Vite 6、Pinia、Vue Router、Element Plus |
| 前端渲染 | Markdown-it、Highlight.js、PDF.js、Three.js、Fetch Event Source |
| 数据库 | PostgreSQL 17 |
| 缓存与锁 | Redis 7.4 |
| 对象存储 | MinIO |
| 向量数据库 | Milvus 3.0.7 + etcd |
| 文档解析 | Apache Tika、PDFBox、RapidOCR Java/JNI、PP-OCRv6 |
| Office 在线编辑 | Collabora Online 26.04 |
| 私有语音识别 | Fun-ASR-Nano、FastAPI、Transformers、Uvicorn |
| 沙箱运行环境 | Docker、Python 3.12、Node.js 22、LibreOffice、FFmpeg |

## 快速开始

### 环境要求

- JDK 17+
- Maven 3.9+（仓库已包含 Maven Wrapper）
- Node.js 22+ 与 npm
- Docker Engine / Docker Desktop，支持 Docker Compose
- 至少 8GB 内存；启用 Milvus、Collabora 和 Fun-ASR-Nano 时建议 16GB 以上

### Docker Compose 部署

1. 准备环境变量：

```powershell
Copy-Item .env.example .env
```

生产环境务必修改 `POSTGRES_PASSWORD`、`REDIS_PASSWORD`、`JWT_SECRET`、`MINIO_ACCESS_KEY`、`MINIO_SECRET_KEY` 和 `COLLABORA_WOPI_SECRET`，不要把 `.env` 提交到 Git。

2. 构建 Agent 会话沙箱镜像：

```powershell
docker build -t harness-sandbox:latest docker/sandbox
```

3. 启动完整服务：

```powershell
docker compose up -d --build
```

4. 打开 `http://localhost`，使用已初始化的管理员账号登录。
   手机端访问 `http://localhost/h5/`。

5. 进入「运维管理 → 模型配置」，选择 OpenAI、Anthropic 或 Ollama 接口兼容方，填写模型地址、模型名称和 API Key。

模型接口不是项目内置服务，需要指向可用的云端 API 或自部署推理服务。若不需要语音识别，可在 `.env` 中设置 `HARNESS_VOICE_ENABLED=false`。

### 本地开发

后端：

```powershell
# 先启动 PostgreSQL、Redis、MinIO、Milvus 等依赖服务
docker compose up -d postgres redis minio milvus-standalone

# 构建并启动后端
.\mvnw.cmd clean package -DskipTests
java -jar harness-server/target/harness-server-0.0.1-SNAPSHOT.jar
```

前端：

```powershell
cd frontend
npm ci
npm run dev
```

前端默认通过 Vite 代理访问后端 API；生产构建命令为 `npm run build`。

移动端 H5：

```powershell
cd h5-app
npm ci
npm run dev
```

H5 开发地址为 `http://localhost:5174/h5/`，生产环境由同一 Nginx 镜像发布在 `/h5/`。

## 关键配置

完整配置见 [.env.example](.env.example) 与 [application.yml](harness-server/src/main/resources/application.yml)。

| 配置项 | 默认值 | 说明 |
| --- | --- | --- |
| `POSTGRES_PASSWORD` | `harness` / 模板占位值 | PostgreSQL 密码 |
| `REDIS_PASSWORD` | `harnessredis` | Redis 认证密码 |
| `JWT_SECRET` | 模板占位值 | JWT 签名密钥，生产必须替换 |
| `HARNESS_DURABLE_ENABLED` | `true` | 启用数据库持久化的 Durable 执行链 |
| `HARNESS_DISTRIBUTED_ENABLED` | `true` | 启用多后端副本与任务租约 |
| `HARNESS_MAX_ITERS` | `50` | 单次任务最大迭代次数 |
| `RAG_EMBEDDING_PROVIDER` | `local` | `local` 离线哈希向量或 `dashscope` 语义向量 |
| `DASHSCOPE_API_KEY` | 空 | 使用 DashScope Embedding 时填写 |
| `RAG_OCR_ENABLED` | `true` | 启用 RapidOCR Java 扫描件识别 |
| `COLLABORA_PUBLIC_URL` | `http://localhost` | 浏览器访问本站的公开地址 |
| `COLLABORA_WOPI_SECRET` | 空 | WOPI 签名密钥，留空时回退到 JWT 密钥 |
| `HARNESS_VOICE_ENABLED` | `true` | 启用私有 Fun-ASR-Nano 语音服务 |
| `ASR_DEVICE` | `cpu` | Fun-ASR-Nano 运行设备，可选 `cpu` 或 CUDA |

## 数据与安全设计

- **权威数据在 PostgreSQL**：用户、角色、会话、消息、轨迹、文件元数据、文档、知识库、任务和模型配置统一持久化。
- **对象数据在 MinIO**：聊天产物、用户文档、编辑后的 Office 文件和沙箱快照以对象形式存储。
- **动态数据在 Redis**：在线登录会话、权限缓存、调度租约和 WOPI 文档锁。
- **权限分离**：每个菜单、按钮和文档操作都有独立权限标识，接口层再次校验资源归属。
- **最小暴露面**：数据库、Redis、MinIO、Milvus 和 Collabora 端口默认只绑定 `127.0.0.1`。
- **密钥管理**：模型 API Key 保存在运维模型配置中；数据库、Redis、JWT、WOPI 等密钥通过环境变量注入。
- **禁止提交敏感文件**：`.env`、日志、浏览器配置、本地缓存、上传文件与构建产物已加入 `.gitignore`。

## 文档导航

- [分布式部署与数据迁移](README-DEPLOY.md)
- [Collabora Online 在线 Office](docs/collabora-online.md)
- [Fun-ASR-Nano 私有语音识别](docs/fun-asr-nano.md)
- [3D 高斯泼溅实景空间](docs/3d-gaussian-splatting.md)
- [RapidOCR Java/JNI 扫描件识别](docs/rapidocr-java.md)
- [AgentScope 并行工具调用问题跟踪](docs/known-issues/agentscope-parallel-tool-results.md)

## 已知事项

- 默认 `local` 向量为离线哈希向量，适合无外部依赖的部署和功能验证；需要语义检索效果时配置 DashScope Embedding。
- 当前 AgentScope 依赖版本为 `2.1.0-beta2`，并行工具调用兼容问题的跟踪记录见上方已知问题文档。
- 仓库不包含生产环境数据库、模型密钥和用户上传文件，部署时应使用新的密钥与独立的业务数据。
## 页面
![img.png](%E9%A1%B5%E9%9D%A2/img.png)
![img_1.png](%E9%A1%B5%E9%9D%A2/img_1.png)
![img_2.png](%E9%A1%B5%E9%9D%A2/img_2.png)
![img_3.png](%E9%A1%B5%E9%9D%A2/img_3.png)
![img_4.png](%E9%A1%B5%E9%9D%A2/img_4.png)
![img_5.png](%E9%A1%B5%E9%9D%A2/img_5.png)
![e83f2614c606d848bd3d7ae358021fe0.jpg](%E9%A1%B5%E9%9D%A2/e83f2614c606d848bd3d7ae358021fe0.jpg)
[80e3b024c8eda9f5340220d9a5798461.mp4](%E9%A1%B5%E9%9D%A2/80e3b024c8eda9f5340220d9a5798461.mp4)

## 开源不易,如果觉得可以赏我几两碎银
![fa10032f6c677da22b9e6eee8f0b06b2.jpg](fa10032f6c677da22b9e6eee8f0b06b2.jpg)
![04e6bc90cc1220bec5c890bf009b1071.jpg](04e6bc90cc1220bec5c890bf009b1071.jpg)
## 不得非法售卖源代码，请尊敬原创作者
## 许可证

本项目采用 [Apache License 2.0](LICENSE)。
