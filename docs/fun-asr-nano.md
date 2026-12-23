# Fun-ASR-Nano 私有语音识别部署

语音输入使用阿里开源的 **Fun-ASR-Nano**：`FunAudioLLM/Fun-ASR-Nano-2512-hf`，固定官方 revision `d93b302ee7fd505e1b3576120fc142fc6f7820e1`，通过 Transformers 5.17.0 原生接口加载，不执行模型仓库的远程 Python 代码。

## 调用链

1. 浏览器使用麦克风录制成 16kHz、单声道、16 位 PCM 的 WAV，最长 60 秒。
2. 点击麦克风结束录音后，前端上传到 `POST /api/voice/transcriptions`。
3. 后端校验登录权限 `chat:voice:transcribe`、文件大小与 WAV 头，再转发到内部 `fun-asr-nano` 服务的 `POST /transcribe`。
4. Fun-ASR-Nano 返回识别文本，前端把文字写入聊天输入框，不会自动发送。

音频只在浏览器、后端和私有模型服务之间流转，不调用第三方云端语音接口。

## 硬件建议

- 模型参数量 800M，原生 `-hf` 权重约 1.66GB，首次启动会下载并缓存到 Docker 卷 `fun-asr-model-cache`。
- **CPU**：默认使用 float32 推理，建议至少 4 核 CPU、8GB 可用内存；4 核 4GB 服务器同时运行 Milvus、Collabora、Java 后端时内存不足。
- **GPU**：建议 NVIDIA GPU 显存 6GB 以上，使用 bfloat16，识别延迟显著低于 CPU。
- 模型是离线识别模型，不是流式模型：点击麦克风开始录音，再次点击结束并转写。

## Docker 启动（CPU）

```powershell
Copy-Item .env.example .env
# 修改 .env 中的 ASR_SERVICE_TOKEN；国内下载慢可设置 HF_ENDPOINT=https://hf-mirror.com
docker compose up -d --build fun-asr-nano backend frontend
```

模型服务和后端都启动后检查：

```powershell
curl.exe http://127.0.0.1:8001/health
```

正常返回示例：

```json
{"status":"ok","model":"FunAudioLLM/Fun-ASR-Nano-2512-hf","device":"cpu","dtype":"float32"}
```

首次下载权重可能需要数分钟，Docker 健康检查的启动等待时间为 15 分钟。后端不依赖模型服务先启动，因此网页其他功能不会被模型下载阻塞。

## 直接测试模型服务

```powershell
curl.exe -X POST "http://127.0.0.1:8001/transcribe?language=zh" `
  -H "Content-Type: audio/wav" `
  -H "X-ASR-Token: change-me-asr-token" `
  --data-binary "@sample.wav"
```

只支持 `audio/wav` 的 16 位 PCM WAV；`language` 可为 `zh`、`en`、`ja`。

## 本地 IDE 连接 `localhost:8001`

只启动模型容器：

```powershell
docker compose up -d --build fun-asr-nano
```

应用配置中已有默认值：

```yaml
harness:
  voice:
    enabled: true
    base-url: http://localhost:8001
```

本地默认不启用内部令牌。若在 `.env` 设置了 `ASR_SERVICE_TOKEN`，本地 IDE 启动后端时需设置相同的 `HARNESS_VOICE_TOKEN`；Docker Compose 会自动将同一个值注入模型服务与后端。

## GPU 部署

默认 Docker 镜像安装 CPU 版 PyTorch，不会要求服务器具备显卡。Windows 本机有 NVIDIA 显卡时，推荐让语音服务运行在 WSL 的 CUDA 环境中，避免在 Docker 里重复下载数 GB 的 CUDA 依赖，也不影响默认 CPU 部署文件。

```powershell
& .\services\fun-asr-nano\start-wsl-gpu.ps1
```

脚本会停止占用 8001 端口的本地 CPU 容器，复用 WSL 中 CUDA 版 PyTorch，并以 bfloat16 启动服务。启动后检查 `/health`，应显示 `device: cuda`：

```powershell
curl.exe http://127.0.0.1:8001/health
```

停止本地 GPU 服务可运行：

```powershell
& .\services\fun-asr-nano\stop-wsl-gpu.ps1
```

本地 GPU 服务运行期间，不要再执行 `docker compose up fun-asr-nano`，否则两个服务会争用 8001 端口。没有 NVIDIA GPU 的服务器继续使用默认 CPU 启动方式即可。

## 环境变量

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `ASR_MODEL_ID` | `FunAudioLLM/Fun-ASR-Nano-2512-hf` | Transformers 原生模型 ID |
| `ASR_MODEL_REVISION` | `d93b302e...` | 固定模型权重 revision |
| `ASR_MODEL_PATH` | 空 | 本地权重目录，设置后优先于模型 ID |
| `HF_ENDPOINT` | `https://huggingface.co` | Hugging Face 下载端点，`.env.example` 默认配置镜像 `https://hf-mirror.com` |
| `ASR_DEVICE` | `auto`（Compose 为 `cpu`） | `cpu`、`cuda`、`cuda:0` |
| `ASR_DTYPE` | `auto`（Compose 为 `float32`） | `float32`、`float16`、`bfloat16` |
| `ASR_THREADS` | `8` | CPU 推理线程数，低延迟场景可按 CPU 核心数调整 |
| `ASR_MAX_NEW_TOKENS` | `384` | 单次识别最大生成 token 数 |
| `ASR_MAX_AUDIO_BYTES` | `12582912` | 最大录音字节数 |
| `ASR_MAX_AUDIO_SECONDS` | `60` | 单次录音最大秒数 |
| `ASR_SERVICE_TOKEN` | 空 | 后端访问模型服务的内部令牌，用 `X-ASR-Token` 传递 |
| `HARNESS_VOICE_ENABLED` | `true` | 后端是否启用语音识别接口 |
| `HARNESS_VOICE_BASE_URL` | `http://localhost:8001` | 后端访问模型服务地址，Compose 内为 `http://fun-asr-nano:8000` |
| `HARNESS_VOICE_TOKEN` | 空 | 与 `ASR_SERVICE_TOKEN` 保持一致 |
| `HARNESS_VOICE_REQUEST_TIMEOUT_SECONDS` | `180` | 后端等待模型转写的超时时间 |

## 权限

语音识别使用独立权限 `chat:voice:transcribe`，在“系统角色 → 对话”下显示为“语音识别”。升级后超级管理员自动拥有；普通角色 `common` 在首次创建该权限时自动授权；其他自定义角色需要管理员在角色权限树中单独勾选。

## 浏览器要求

浏览器麦克风 API 需要 **HTTPS 或 localhost**。使用 HTTP 访问公网域名/IP 时，浏览器会禁止调用麦克风；需为站点配置 HTTPS 后再使用语音输入。
