FROM python:3.12-slim

ARG TORCH_INDEX_URL=https://download.pytorch.org/whl/cpu
ARG TORCH_VERSION=2.10.0
ARG TORCH_VARIANT=+cpu

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    HF_HOME=/models/cache \
    ASR_MODEL_ID=FunAudioLLM/Fun-ASR-Nano-2512-hf \
    ASR_MODEL_REVISION=d93b302ee7fd505e1b3576120fc142fc6f7820e1 \
    ASR_DEVICE=auto \
    ASR_DTYPE=auto \
    ASR_THREADS=8 \
    ASR_MAX_NEW_TOKENS=384 \
    ASR_MAX_AUDIO_BYTES=12582912 \
    ASR_MAX_AUDIO_SECONDS=60

WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends libsndfile1 libgomp1 \
    && rm -rf /var/lib/apt/lists/*

COPY requirements.txt ./
RUN python -m pip install --upgrade pip \
    && python -m pip install --index-url "${TORCH_INDEX_URL}" \
        "torch==${TORCH_VERSION}${TORCH_VARIANT}" \
        "torchaudio==${TORCH_VERSION}${TORCH_VARIANT}" \
    && python -m pip install -r requirements.txt \
    && python -m pip check

COPY app.py audio_utils.py ./

EXPOSE 8000

CMD ["uvicorn", "app:app", "--host", "0.0.0.0", "--port", "8000"]
