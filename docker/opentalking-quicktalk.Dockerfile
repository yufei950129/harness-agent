FROM python:3.11-slim-bookworm

ENV PYTHONUNBUFFERED=1 \
    PIP_DISABLE_PIP_VERSION_CHECK=1 \
    PIP_DEFAULT_TIMEOUT=300 \
    PIP_INDEX_URL=https://pypi.tuna.tsinghua.edu.cn/simple \
    HF_HUB_DISABLE_TELEMETRY=1

WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends \
        build-essential \
        curl \
        ffmpeg \
        libgl1 \
        libglib2.0-0 \
        libgomp1 \
    && rm -rf /var/lib/apt/lists/*

COPY pyproject.toml uv.lock README.md LICENSE ./
COPY opentalking ./opentalking
COPY apps ./apps
COPY configs ./configs
COPY examples ./examples

ENV UV_CACHE_DIR=/opt/uv-cache \
    UV_LINK_MODE=copy

RUN pip install --no-cache-dir uv==0.14.0 \
    && uv sync --frozen --extra models --extra quicktalk-cuda --python 3.11 \
    && rm -rf /opt/uv-cache

# onnxruntime and onnxruntime-gpu share the same Python module. Keeping both in one venv mixes
# mismatched native libraries and breaks InsightFace/QuickTalk face detection.
RUN uv pip uninstall --python /app/.venv/bin/python onnxruntime \
    && uv pip install --python /app/.venv/bin/python --reinstall --no-deps onnxruntime-gpu==1.26.0

ENV PATH="/app/.venv/bin:${PATH}"

ENV OPENTALKING_API_HOST=0.0.0.0 \
    OPENTALKING_API_PORT=8000 \
    OPENTALKING_LLM_PROVIDER=openai_compatible \
    OPENTALKING_LLM_BASE_URL=http://echo-llm:18080/v1 \
    OPENTALKING_LLM_API_KEY=harness-local-echo \
    OPENTALKING_LLM_MODEL=harness-echo \
    OPENTALKING_AVATARS_DIR=/data/avatars \
    OPENTALKING_DEFAULT_MODEL=quicktalk \
    OPENTALKING_QUICKTALK_BACKEND=local \
    OPENTALKING_QUICKTALK_ASSET_ROOT=/models/quicktalk \
    OPENTALKING_QUICKTALK_WORKER_CACHE=1 \
    OPENTALKING_TORCH_DEVICE=cuda:0 \
    OPENTALKING_TTS_DEFAULT_PROVIDER=edge \
    OPENTALKING_TTS_EDGE_VOICE=zh-CN-XiaoxiaoNeural \
    OPENTALKING_STT_DEFAULT_PROVIDER=sensevoice \
    OPENTALKING_STT_PREWARM_ON_STARTUP=0 \
    OPENTALKING_INFERENCE_MOCK=0

EXPOSE 8000

HEALTHCHECK --interval=15s --timeout=5s --start-period=90s --retries=20 \
    CMD curl -fsS http://127.0.0.1:8000/health || exit 1

CMD ["opentalking-unified"]
