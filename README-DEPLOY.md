# HarnessAgent 分布式部署

本项目的生产形态为“Nginx + 多后端副本 + PostgreSQL 17 + MinIO”。数据库、会话状态、轨迹和文件元数据统一存储在 PostgreSQL；聊天产物和沙箱快照统一存储在 MinIO，不再依赖某一台后端服务器的本地文件。

## 启动

```powershell
Copy-Item .env.example .env
# 编辑 .env，设置 POSTGRES_PASSWORD、JWT_SECRET 和模型 API Key
docker compose up -d --build
```

默认启动 1 个 PostgreSQL、1 个 MinIO、2 个后端副本和 1 个前端 Nginx。后端副本通过 PostgreSQL 租约表 `t_execution_leases` 协调定时任务和计划模式切换，避免同一任务被多副本重复执行。

桌面端入口为 `http://服务器地址/`，手机端 H5 入口为 `http://服务器地址/h5/`；两端复用同一后端、账号权限、模型配置与 Durable 会话。

MinIO API 默认发布在 `127.0.0.1:9000`，管理控制台在 `127.0.0.1:9001`。生产环境应修改 `MINIO_ACCESS_KEY`、`MINIO_SECRET_KEY`，并通过防火墙限制这两个端口。

文件访问规则：

- 文件列表只接受 `sessionId`，根目录固定为当前用户、当前会话的工作区。
- 产物下载/预览只接受 `sessionId + artifactId`，由后端校验会话归属后从 MinIO 流式返回。
- 数据库不保存宿主机文件路径，只保存所属用户、会话、对象键、大小和 SHA-256。
- 沙箱隔离级别为 `SESSION`，同一用户的不同会话不共享容器。

Durable 执行默认由 `HARNESS_DURABLE_ENABLED=true` 开启。Session、Turn、事件和冻结的 Agent 定义都写入同一 PostgreSQL；前端重试同一条请求时必须复用 `requestId`，SSE 断线重连时携带最近一次 committed `cursor`。Durable 模式下计划模式已冻结在定义版本中，暂不支持在运行中的会话直接切换。

Office 文档的右侧在线编辑由 Collabora Online 提供，配置、架构和部署注意事项见 [docs/collabora-online.md](docs/collabora-online.md)。

语音输入由本地私有 Fun-ASR-Nano 服务提供，模型推理地址、Docker 启动方式、CPU/GPU 资源配置和接口说明见 [docs/fun-asr-nano.md](docs/fun-asr-nano.md)。首次启动会下载约 1.66GB 权重并缓存到 `fun-asr-model-cache` 卷。

## 常用命令

```powershell
docker compose ps
docker compose logs -f backend
docker compose up -d --scale backend=3
```

PostgreSQL 端口只绑定到宿主机 `127.0.0.1:5432`，用于本机开发与测试；生产环境无需对外发布数据库端口。

## 从 H2 迁移

历史 H2 文件位于 `.agentscope/data/harness-db.mv.db`。现有系统使用 Hibernate `ddl-auto: update` 自动建表，建议按以下顺序迁移：

1. 启动 PostgreSQL 并完成新版本建表。
2. 使用旧版本 H2 数据库导出业务表数据（用户、会话、自定义智能体等）。
3. 使用 PostgreSQL 客户端将导出数据写入新表，或编写一次性 ETL 脚本。
4. 校验行数和关键会话后，将旧 H2 文件归档备份。

本仓库默认不删除 `.agentscope/data/harness-db.mv.db`，它会作为历史数据备份保留。
