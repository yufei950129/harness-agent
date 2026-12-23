# OpenTalking 数字人集成（Docker GPU）

本项目的数字人方案使用 **OpenTalking + QuickTalk local** 提供 TTS、口型驱动和 WebRTC 音视频输出。HarnessAgent 继续负责 Fun-ASR 语音识别、智能体执行、知识库、工具权限和对话记录。

## 运行架构

```text
线上浏览器 / H5
  │ HTTPS：/api、/opentalking 信令
  ▼
线上 Nginx（TCP 443）
  ├─ HTTPS（ALPN h2/http1.1）→ 线上前端与后端
  │    └─ /opentalking/ → 花生壳 HTTPS 映射 → 本地 OpenTalking
  └─ TURN TLS（无 HTTP ALPN）→ 线上 coturn（172.18.0.1:5349）
                                      ▲
本地 OpenTalking 容器 (localhost:8210 → 8000) │ WebRTC relay（turns:123.206.126.189:443?transport=tcp）
  ├─ QuickTalk local：CUDA 口型驱动
  ├─ Edge TTS：默认中文音色 zh-CN-XiaoxiaoNeural
  └─ /sessions/{id}/speak
          │ OpenAI-compatible chat/completions
          ▼
harness-opentalking-echo-llm（本地回显侧车）
```

HarnessAgent 已经把智能体模型输出切成句发送给 `/sessions/{id}/speak`。当前 OpenTalking 的 speak 流水线仍要求先调用一个 LLM，因此项目启动一个本地回显 LLM 容器，把 Harness 已经生成好的句子原样交给 OpenTalking 做 TTS 和口型，不再调用第二个大模型。

## 本地目录

```text
D:\gitee\opentalking                  OpenTalking 源码与 uv.lock（Docker build context）
D:\gitee\opentalking-data\models       QuickTalk 权重及人脸缓存
D:\gitee\opentalking-data\avatars      可编辑的形象资产库
D:\gitee\opentalking-data\data          音色 SQLite、音色上传等持久化数据
```

QuickTalk 权重来自 `datascale-ai/quicktalk`，关键文件已校验：

- `quicktalk.pth`：`fc8a7ea025c99a471ef00738874be5ecb6b5dfaf88ff6a1255a5d45a05d73001`
- `repair.npy`：`9ea50edde851bf3b12aa22d67b6f0db4f2930f3d9b7b3febcbd383e14117bfca`
- `chinese-hubert-large/pytorch_model.bin`：`9cf43abec3f0410ad6854afa4d376c69ccb364b48ddddfd25c4c5aa16398eab0`

## Docker 部署

需要 Docker Desktop（Linux containers）及 NVIDIA 容器运行时。当前 Compose 配置位于：

```text
docker/opentalking-local-compose.yml
docker/opentalking-quicktalk.Dockerfile
docker/opentalking_echo_llm.py
```

构建镜像（只有源码或 Dockerfile 变化时才需要）：

```powershell
docker compose -f docker\opentalking-local-compose.yml build
```

如果本机 Docker 需要经过 Clash 7897 下载依赖，可先使用临时桥接端口 17897，然后：

```powershell
docker compose -f docker\opentalking-local-compose.yml build `
  --build-arg HTTP_PROXY=http://host.docker.internal:17897 `
  --build-arg HTTPS_PROXY=http://host.docker.internal:17897 `
  --build-arg http_proxy=http://host.docker.internal:17897 `
  --build-arg https_proxy=http://host.docker.internal:17897
```

启动与停止：

```powershell
powershell -ExecutionPolicy Bypass -File services\opentalking\start-local.ps1
powershell -ExecutionPolicy Bypass -File services\opentalking\stop-local.ps1
```

或直接执行：

```powershell
docker compose -f docker\opentalking-local-compose.yml up -d
docker compose -f docker\opentalking-local-compose.yml down
```

容器配置：

- `harness-opentalking-local`：QuickTalk GPU 合成服务，宿主机 `8210` → 容器 `8000`，挂载 GPU。
- `harness-opentalking-echo-llm`：本地回显 LLM 侧车，只在 Compose 网络内提供 `18080`。
- `harness-opentalking-turn`：本地开发用 TURN 中继，保留用于局域网直连调试。当前正式链路默认通过线上 coturn 的 TURN TLS 443 中继，容器配置为 `OPENTALKING_WEBRTC_TURN_URLS=turns:123.206.126.189:443?transport=tcp`。
- 模型、形象和音色数据使用宿主机目录挂载，容器重建后不会丢失。

## 验证

```powershell
Invoke-RestMethod http://127.0.0.1:8210/health
Invoke-RestMethod http://127.0.0.1:8210/models
docker logs --tail 80 harness-opentalking-local
```

`/models` 中应出现：

```json
{"id":"quicktalk","backend":"local","connected":true,"reason":"local_runtime"}
```

首次使用某个形象会生成 QuickTalk 人脸缓存，可能在 `D:\gitee\opentalking-data\models\quicktalk\.face_cache_v3` 写入约 50MB；缓存命中后的会话初始化会明显加快。

## 项目配置

- 后端：`harness.digital-human.base-url` 默认 `http://localhost:8210`，可用 `HARNESS_DIGITAL_HUMAN_BASE_URL` 覆盖。
- Web/H5 开发代理：`/opentalking` → `http://127.0.0.1:8210`。
- WebRTC 媒体：线上公网只开放 TCP 80/443，Nginx 在 443 端口按 TLS ALPN 将 HTTPS 与 TURN TLS 分流；浏览器和本地 OpenTalking 均使用 `relay` 策略经 `turns:123.206.126.189:443?transport=tcp` 中继，无需开放 UDP 3478 或 49160-49200。前端只有在 `RTCPeerConnection.connectionState=connected` 后才显示“已连接”。
- 本地生产构建：使用 `VITE_OPENTALKING_URL=/opentalking`，由 `nginx-public.conf` 同源转发到 OpenTalking，避免浏览器跨域和写死本地端口。
- 正式前端构建：设置 `VITE_OPENTALKING_URL` 指向可访问的 OpenTalking 地址。
- WebRTC 候选地址需要统一改写时设置 `VITE_OPENTALKING_MEDIA_HOST`。
- 3DGS 训练通过 `services/opentalking/start-local.ps1`、`stop-local.ps1` 暂停和恢复 GPU 数字人。

## 配置迁移

- 旧版数字人的默认配置会自动迁移为 OpenTalking 的 `companion` 形象、`quicktalk` 模型、`edge` TTS 和 `zh-CN-XiaoxiaoNeural` 音色。
- 旧版定制形象不会自动复制，需要在“运维管理 → 数字人管理”中重新上传视频创建 OpenTalking 形象。
- 项目代码只连接本地 Docker OpenTalking；线上不自动部署数字人服务。线上只部署信令反向代理和 TURN TLS 中继，数字人推理、形象与音色数据仍保存在本地电脑。
- 线上 `HARNESS_3DGS_TRAINING_ENABLED=false`，3DGS 菜单权限未创建；当前线上只开放数字人管理、我的数字人及实时语音对话能力。
