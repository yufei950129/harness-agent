from __future__ import annotations

import io
import math
import struct
import sys
import unittest
import wave
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from audio_utils import AudioValidationError, decode_wav  # noqa: E402


def make_wav(seconds: float, rate: int = 16000, amplitude: float = 0.2) -> bytes:
    frame_count = int(seconds * rate)
    frames = bytearray()
    for index in range(frame_count):
        value = int(amplitude * 32767 * math.sin(2 * math.pi * 220 * index / rate))
        frames.extend(struct.pack("<h", value))
    buffer = io.BytesIO()
    with wave.open(buffer, "wb") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(rate)
        wav.writeframes(bytes(frames))
    return buffer.getvalue()


class AudioUtilsTest(unittest.TestCase):
    def test_decode_16k_wav(self) -> None:
        audio, duration = decode_wav(
            make_wav(1.0),
            max_bytes=1024 * 1024,
            max_seconds=60,
        )
        self.assertEqual(audio.dtype.name, "float32")
        self.assertEqual(audio.size, 16000)
        self.assertAlmostEqual(duration, 1.0, places=2)

    def test_resample_48k_wav_to_16k(self) -> None:
        audio, duration = decode_wav(
            make_wav(1.0, rate=48000),
            max_bytes=1024 * 1024,
            max_seconds=60,
        )
        self.assertEqual(audio.size, 16000)
        self.assertAlmostEqual(duration, 1.0, places=2)

    def test_rejects_silent_audio(self) -> None:
        with self.assertRaisesRegex(AudioValidationError, "有效语音"):
            decode_wav(make_wav(1.0, amplitude=0.0), max_bytes=1024 * 1024, max_seconds=60)

    def test_rejects_too_long_audio(self) -> None:
        with self.assertRaisesRegex(AudioValidationError, "不能超过"):
            decode_wav(make_wav(2.0), max_bytes=1024 * 1024, max_seconds=1)

    def test_rejects_non_wav_payload(self) -> None:
        with self.assertRaisesRegex(AudioValidationError, "WAV"):
            decode_wav(b"not a wav file" * 10, max_bytes=1024 * 1024, max_seconds=60)


if __name__ == "__main__":
    unittest.main()
