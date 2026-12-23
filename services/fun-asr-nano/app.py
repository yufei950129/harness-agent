"""Fun-ASR-Nano 本地推理服务，供 HarnessAgent 后端内部调用。"""

from __future__ import annotations

import logging
import os
import secrets
import threading
import time
from contextlib import asynccontextmanager
from typing import Optional

import numpy as np
import torch
from fastapi import FastAPI, Header, HTTPException, Request
from fastapi.responses import JSONResponse
from starlette.concurrency import run_in_threadpool
from transformers import AutoModelForSpeechSeq2Seq, AutoProcessor

from audio_utils import AudioValidationError, decode_wav

logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
logger = logging.getLogger("fun-asr-nano")


def env_int(name: str, default: int) -> int:
    raw = os.getenv(name, str(default)).strip()
    try:
        return int(raw)
    except ValueError as error:
        raise RuntimeError(f"环境变量 {name} 必须是整数，当前值：{raw}") from error


def env_float(name: str, default: float) -> float:
    raw = os.getenv(name, str(default)).strip()
    try:
        return float(raw)
    except ValueError as error:
        raise RuntimeError(f"环境变量 {name} 必须是数字，当前值：{raw}") from error


MODEL_ID = os.getenv("ASR_MODEL_ID", "FunAudioLLM/Fun-ASR-Nano-2512-hf").strip()
MODEL_REVISION = os.getenv(
    "ASR_MODEL_REVISION", "d93b302ee7fd505e1b3576120fc142fc6f7820e1"
).strip()
MODEL_PATH = os.getenv("ASR_MODEL_PATH", "").strip()
DEVICE_REQUEST = os.getenv("ASR_DEVICE", "auto").strip().lower() or "auto"
DTYPE_REQUEST = os.getenv("ASR_DTYPE", "auto").strip().lower() or "auto"
THREADS = max(1, env_int("ASR_THREADS", 4))
MAX_NEW_TOKENS = max(32, env_int("ASR_MAX_NEW_TOKENS", 384))
MAX_AUDIO_BYTES = max(1024, env_int("ASR_MAX_AUDIO_BYTES", 12 * 1024 * 1024))
MAX_AUDIO_SECONDS = env_float("ASR_MAX_AUDIO_SECONDS", 60.0)
SERVICE_TOKEN = os.getenv("ASR_SERVICE_TOKEN", "").strip()

SUPPORTED_LANGUAGES = {"zh", "en", "ja"}

processor: AutoProcessor | None = None
model: AutoModelForSpeechSeq2Seq | None = None
model_device = "cpu"
model_dtype = torch.float32
inference_lock = threading.Lock()


def resolve_device() -> str:
    if DEVICE_REQUEST == "auto":
        return "cuda" if torch.cuda.is_available() else "cpu"
    if DEVICE_REQUEST.startswith("cuda") and not torch.cuda.is_available():
        raise RuntimeError("ASR_DEVICE 指定了 CUDA，但当前环境没有可用的 NVIDIA GPU/PyTorch CUDA")
    return DEVICE_REQUEST


def resolve_dtype(device: str) -> torch.dtype:
    mapping = {
        "float32": torch.float32,
        "float16": torch.float16,
        "bfloat16": torch.bfloat16,
    }
    if DTYPE_REQUEST == "auto":
        if device == "cpu":
            return torch.float32
        if torch.cuda.is_bf16_supported():
            return torch.bfloat16
        return torch.float16
    if DTYPE_REQUEST not in mapping:
        raise RuntimeError("ASR_DTYPE 仅支持 auto、float32、float16、bfloat16")
    if device == "cpu" and DTYPE_REQUEST != "float32":
        raise RuntimeError("CPU 推理请使用 ASR_DTYPE=float32")
    return mapping[DTYPE_REQUEST]


def load_model() -> None:
    global processor, model, model_device, model_dtype
    torch.set_num_threads(THREADS)
    model_device = resolve_device()
    model_dtype = resolve_dtype(model_device)
    source = MODEL_PATH or MODEL_ID
    common = {"trust_remote_code": False, "token": False}
    if not MODEL_PATH:
        common["revision"] = MODEL_REVISION

    logger.info(
        "loading model=%s revision=%s device=%s dtype=%s threads=%s",
        MODEL_PATH or MODEL_ID,
        MODEL_REVISION if not MODEL_PATH else "local",
        model_device,
        model_dtype,
        THREADS,
    )
    processor = AutoProcessor.from_pretrained(source, **common)
    model = AutoModelForSpeechSeq2Seq.from_pretrained(source, dtype=model_dtype, **common)
    model = model.to(model_device).eval()
    logger.info("Fun-ASR-Nano model ready on %s", model_device)


def move_model_inputs(prepared, device: str, dtype: torch.dtype) -> dict[str, torch.Tensor]:
    moved: dict[str, torch.Tensor] = {}
    for name, value in prepared.items():
        if not isinstance(value, torch.Tensor):
            continue
        tensor = value.to(device)
        if tensor.is_floating_point():
            tensor = tensor.to(dtype=dtype)
        moved[name] = tensor
    return moved


def warmup_model() -> None:
    """提前初始化 CUDA 内核，避免模型就绪后的第一句识别额外等待数秒。"""
    if processor is None or model is None or not model_device.startswith("cuda"):
        return
    started_at = time.perf_counter()
    audio = np.zeros(16000, dtype=np.float32)
    prepared = processor.apply_transcription_request(
        audio=audio,
        language="zh",
        processor_kwargs={
            "return_tensors": "pt",
            "audio_kwargs": {"sampling_rate": 16000},
            "text_kwargs": {"padding": True},
        },
    )
    inputs = move_model_inputs(prepared, model_device, model_dtype)
    with inference_lock, torch.inference_mode():
        model.generate(**inputs, max_new_tokens=8, do_sample=False)
        if torch.cuda.is_available():
            torch.cuda.synchronize()
    logger.info("CUDA warmup finished in %.3fs", time.perf_counter() - started_at)


def transcribe_audio_bytes(data: bytes, language: str) -> dict[str, object]:
    if processor is None or model is None:
        raise HTTPException(status_code=503, detail="语音识别模型尚未加载完成")

    audio, duration_seconds = decode_wav(
        data,
        max_bytes=MAX_AUDIO_BYTES,
        max_seconds=MAX_AUDIO_SECONDS,
    )
    started_at = time.perf_counter()
    with inference_lock:
        prepared = processor.apply_transcription_request(
            audio=audio,
            language=language,
            processor_kwargs={
                "return_tensors": "pt",
                "audio_kwargs": {"sampling_rate": 16000},
                "text_kwargs": {"padding": True},
            },
        )
        inputs = move_model_inputs(prepared, model_device, model_dtype)
        input_width = int(inputs["input_ids"].shape[1])
        with torch.inference_mode():
            generated = model.generate(
                **inputs,
                max_new_tokens=MAX_NEW_TOKENS,
                do_sample=False,
            )
        new_tokens = generated[:, input_width:]
        text = processor.batch_decode(new_tokens, skip_special_tokens=True)[0].strip()
    processing_ms = int(round((time.perf_counter() - started_at) * 1000))
    logger.info(
        "transcribed language=%s duration=%.2fs processing=%dms chars=%d",
        language,
        duration_seconds,
        processing_ms,
        len(text),
    )
    return {
        "text": text,
        "language": language,
        "duration_seconds": round(duration_seconds, 3),
        "processing_ms": processing_ms,
        "model": MODEL_ID,
    }


@asynccontextmanager
async def lifespan(_: FastAPI):
    await run_in_threadpool(load_model)
    await run_in_threadpool(warmup_model)
    yield


app = FastAPI(title="Harness Fun-ASR-Nano", version="1.0.0", lifespan=lifespan)


@app.get("/health")
async def health() -> JSONResponse:
    ready = processor is not None and model is not None
    payload = {
        "status": "ok" if ready else "starting",
        "model": MODEL_ID,
        "revision": MODEL_REVISION if not MODEL_PATH else "local",
        "device": model_device,
        "dtype": str(model_dtype).replace("torch.", ""),
        "max_audio_seconds": int(MAX_AUDIO_SECONDS),
    }
    return JSONResponse(status_code=200 if ready else 503, content=payload)


@app.post("/transcribe")
async def transcribe(
    request: Request,
    language: str = "zh",
    x_asr_token: Optional[str] = Header(default=None, alias="X-ASR-Token"),
) -> dict[str, object]:
    if SERVICE_TOKEN and (
        x_asr_token is None or not secrets.compare_digest(x_asr_token, SERVICE_TOKEN)
    ):
        raise HTTPException(status_code=401, detail="语音识别服务鉴权失败")

    normalized_language = language.strip().lower()
    if normalized_language not in SUPPORTED_LANGUAGES:
        raise HTTPException(status_code=400, detail="language 仅支持 zh、en、ja")

    content_type = request.headers.get("content-type", "").split(";", 1)[0].strip().lower()
    if content_type not in {"audio/wav", "audio/x-wav", "audio/wave", "application/octet-stream"}:
        raise HTTPException(status_code=415, detail="仅支持 WAV 音频")

    payload = bytearray()
    async for chunk in request.stream():
        payload.extend(chunk)
        if len(payload) > MAX_AUDIO_BYTES:
            raise HTTPException(status_code=413, detail="录音文件过大，请缩短录音后重试")
    if not payload:
        raise HTTPException(status_code=400, detail="录音文件不能为空")

    try:
        return await run_in_threadpool(transcribe_audio_bytes, bytes(payload), normalized_language)
    except AudioValidationError as error:
        raise HTTPException(status_code=400, detail=str(error)) from error
    except HTTPException:
        raise
    except torch.cuda.OutOfMemoryError as error:
        logger.exception("CUDA out of memory during transcription")
        raise HTTPException(status_code=503, detail="语音识别显存不足，请稍后重试") from error
    except Exception as error:
        logger.exception("Failed to transcribe audio")
        raise HTTPException(status_code=500, detail="语音识别失败，请稍后重试") from error
