"""WAV 解码与校验工具；不依赖模型运行时，便于独立测试。"""

from __future__ import annotations

import io
import wave

import numpy as np

TARGET_SAMPLE_RATE = 16000


class AudioValidationError(ValueError):
    """录音格式或内容不符合语音输入要求。"""


def resample_linear(audio: np.ndarray, input_rate: int, target_rate: int) -> np.ndarray:
    """使用线性插值把单声道波形重采样到目标采样率。"""
    if input_rate == target_rate:
        return np.ascontiguousarray(audio, dtype=np.float32)
    if audio.size == 0:
        return np.zeros(0, dtype=np.float32)
    target_length = max(1, int(round(audio.size * target_rate / input_rate)))
    old_positions = np.arange(audio.size, dtype=np.float64)
    new_positions = np.linspace(0, audio.size - 1, target_length, dtype=np.float64)
    resampled = np.interp(new_positions, old_positions, audio.astype(np.float64))
    return np.ascontiguousarray(resampled, dtype=np.float32)


def decode_wav(
    data: bytes,
    *,
    max_bytes: int,
    max_seconds: float,
    min_seconds: float = 0.25,
) -> tuple[np.ndarray, float]:
    """校验并解码 PCM16 WAV，返回 16kHz 单声道 float32 波形和原始时长。"""
    if not data:
        raise AudioValidationError("录音文件不能为空")
    if len(data) > max_bytes:
        raise AudioValidationError("录音文件过大，请缩短录音后重试")
    if len(data) < 44 or data[:4] != b"RIFF" or data[8:12] != b"WAVE":
        raise AudioValidationError("仅支持 WAV 格式录音")

    try:
        with wave.open(io.BytesIO(data), "rb") as wav:
            if wav.getcomptype() != "NONE":
                raise AudioValidationError("仅支持未压缩的 PCM WAV 录音")
            channels = wav.getnchannels()
            sample_width = wav.getsampwidth()
            sample_rate = wav.getframerate()
            frame_count = wav.getnframes()
            raw = wav.readframes(frame_count)
    except AudioValidationError:
        raise
    except (wave.Error, EOFError) as error:
        raise AudioValidationError("WAV 录音文件损坏或格式不受支持") from error

    if channels < 1 or sample_rate <= 0 or frame_count <= 0:
        raise AudioValidationError("录音内容为空")
    if sample_width != 2:
        raise AudioValidationError("仅支持 16 位 PCM WAV 录音")
    expected_bytes = frame_count * channels * sample_width
    if len(raw) < expected_bytes:
        raise AudioValidationError("WAV 录音数据不完整")

    samples = np.frombuffer(raw[:expected_bytes], dtype="<i2").astype(np.float32) / 32768.0
    if channels > 1:
        samples = samples.reshape(-1, channels).mean(axis=1)

    duration = samples.size / float(sample_rate)
    if duration < min_seconds:
        raise AudioValidationError("录音时间太短，请说完后再结束")
    if duration > max_seconds:
        raise AudioValidationError(f"单次语音输入不能超过 {int(max_seconds)} 秒")

    resampled = resample_linear(samples, sample_rate, TARGET_SAMPLE_RATE)
    rms = float(np.sqrt(np.mean(np.square(resampled, dtype=np.float64))))
    if not np.isfinite(rms) or rms < 0.00005:
        raise AudioValidationError("没有检测到有效语音，请靠近麦克风后重试")
    return resampled, duration
