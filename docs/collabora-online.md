# Collabora Online 在线 Office

右侧文件面板可通过 Collabora Online 直接编辑 DOCX、XLSX、PPTX、ODT、ODS、ODP、RTF、CSV/TSV，并把保存内容回写到原产物。

## 架构

- 浏览器请求后端创建编辑会话；后端校验用户、会话和产物归属，签发仅限单个文件、短时有效的 WOPI token。
- 前端把 token 通过隐藏 POST 表单交给 Collabora iframe，避免把 token 放在 iframe URL 中。
- Collabora 容器只通过内部 Docker 网络访问 `/api/wopi/**`，完成 CheckFileInfo、GetFile、PutFile 和文档锁协议。
- 编辑锁保存在 Redis；多个后端副本可以共享同一文件的锁和版本。
- 保存时先替换 MinIO 中的权威对象，再更新 `t_file_changes` 的大小与 SHA-256，并尽力同步会话工作区副本。
- WOPI token 默认有效期 1 小时，编辑锁默认 30 分钟续期；单文件默认上限 50MB。

## Docker Compose 配置

`docker-compose.yml` 已包含 `collabora` 服务，并把浏览器访问地址、WOPI 内部地址和签名密钥传给后端。至少应在 `.env` 配置：

```dotenv
# 浏览器实际访问本系统的源站，末尾不要带路径
COLLABORA_PUBLIC_URL=https://your-domain.example
# 建议独立生成；留空时回退到 JWT_SECRET
COLLABORA_WOPI_SECRET=生成足够长的随机字符串
COLLABORA_IMAGE=collabora/code:26.04.6.2.1
```

`COLLABORA_PUBLIC_URL` 必须与浏览器地址栏的协议和主机一致，否则 Collabora 的 PostMessage 来源校验或资源地址会失败。

本地可以只启动 Collabora：

```powershell
docker compose up -d collabora
```

访问 `http://localhost:9980/hosting/discovery` 应返回 WOPI discovery XML。开发服务器会把 `/browser`、`/cool`、`/loleaflet`、`/lool`、`/hosting` 代理到本机 9980 端口。

## 使用

1. 登录后打开包含 DOCX/XLSX/PPTX/CSV 等产物的会话。
2. 点击产物卡片的“打开”或“打开方式 → LibreOffice 在线编辑”。
3. 文档在右侧标签页中加载，编辑内容由 Collabora 自动保存。
4. 关闭标签后重新打开或点击“快速预览”，可看到已保存的新版本。

## 部署注意

- `collabora/code` 是开发版镜像，适合验证与内部试用；正式生产应按组织的开源构建或商业支持方案选择版本，不要把它等同于带 SLA 的企业版。
- Collabora 默认占用较高内存，Compose 示例限制为 1.5GB/2 CPU，并显式预热 4 个子进程；2 核 4G 主机与后端、Milvus、沙箱同机部署时应先做并发压测。冷启动需要加载办公引擎，首次约 5～8 秒，容器保持运行后新文档使用预热子进程，不应频繁重启。
- 反向代理必须保留 WebSocket Upgrade，并代理 `/browser`、`/cool`、`/loleaflet`、`/lool`、`/hosting`。
- 生产环境由 Nginx 等反向代理终止 HTTPS 时，Collabora 必须配置 `--o:ssl.enable=false --o:ssl.termination=true`（不要再设置 `--o:net.proto=http`），且反向代理要对上述路径传递 `X-Forwarded-Proto: https`。否则编辑器页面会生成 `ws://` 地址，在 HTTPS 页面中被浏览器以“insecure WebSocket”拦截；正确配置后页面应生成 `wss://` 地址。
- `/api/wopi/**` 是 Collabora 使用的短时令牌入口，不经浏览器登录 JWT；必须通过内网访问并限制在反向代理之外。生产反向代理不要公开转发 `/api/wopi/**` 给任意外部来源。
- 当前 WOPI token 采用 HMAC 签名和文件范围绑定；若面向高对抗环境，可进一步启用 Collabora proof-key 校验与访问来源白名单。
