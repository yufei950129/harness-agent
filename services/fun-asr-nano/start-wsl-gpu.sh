#!/bin/sh
set -eu

ROOT="${HARNESS_ROOT:-/mnt/d/gitee/HarnessAgent}"
cd "$ROOT/services/fun-asr-nano"

# 替换旧的 WSL GPU 推理进程；不会影响 OpenTalking 的独立进程。
python -c "import glob,os,signal; me=os.getpid(); parent=os.getppid(); [(os.kill(int(p.rsplit('/',1)[1]),signal.SIGTERM)) for p in glob.glob('/proc/[0-9]*') if p.rsplit('/',1)[1].isdigit() and int(p.rsplit('/',1)[1]) not in (me,parent) and os.path.exists(p+'/cmdline') and b'/opt/fun-asr-venv' in open(p+'/cmdline','rb').read() and b'app:app' in open(p+'/cmdline','rb').read()]" 2>/dev/null || true
sleep 1

export ASR_MODEL_PATH="${ASR_MODEL_PATH:-/mnt/d/gitee/.models/fun-asr-nano}"
export ASR_DEVICE="${ASR_DEVICE:-cuda}"
export ASR_DTYPE="${ASR_DTYPE:-auto}"
export ASR_MAX_NEW_TOKENS="${ASR_MAX_NEW_TOKENS:-384}"
export ASR_MAX_AUDIO_SECONDS="${ASR_MAX_AUDIO_SECONDS:-60}"
export ASR_MAX_AUDIO_BYTES="${ASR_MAX_AUDIO_BYTES:-12582912}"
export PYTHONUNBUFFERED=1

exec /opt/fun-asr-venv/bin/python -m uvicorn app:app --host 0.0.0.0 --port 8002
