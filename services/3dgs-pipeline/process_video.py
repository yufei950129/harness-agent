#!/usr/bin/env python3
"""把单个视频抽帧、筛选清晰画面并运行 COLMAP 位姿重建。"""

from __future__ import annotations

import argparse
import json
import math
import shutil
import subprocess
import sys
import time
from pathlib import Path

import cv2
import numpy as np
import pycolmap


def emit(percent: float, stage: str, message: str, **details) -> None:
    payload = {
        "percent": round(max(0.0, min(100.0, percent)), 2),
        "stage": stage,
        "message": message,
        **details,
    }
    print("PROGRESS:" + json.dumps(payload, ensure_ascii=False), flush=True)


def run_command(command: list[str], log_path: Path, label: str) -> None:
    log_path.parent.mkdir(parents=True, exist_ok=True)
    with log_path.open("w", encoding="utf-8", errors="replace") as log:
        completed = subprocess.run(
            command,
            stdout=log,
            stderr=subprocess.STDOUT,
            text=True,
            check=False,
        )
    if completed.returncode != 0:
        tail = ""
        try:
            tail = "\n".join(log_path.read_text(encoding="utf-8", errors="replace").splitlines()[-12:])
        except OSError:
            pass
        raise RuntimeError(f"{label}失败（exit={completed.returncode}）\n{tail}")


def probe_duration(video: Path) -> float:
    completed = subprocess.run(
        [
            "ffprobe",
            "-v",
            "error",
            "-show_entries",
            "format=duration",
            "-of",
            "default=noprint_wrappers=1:nokey=1",
            str(video),
        ],
        capture_output=True,
        text=True,
        check=False,
    )
    try:
        return max(0.1, float(completed.stdout.strip()))
    except ValueError:
        return 0.0


def model_image_count(model_dir: Path) -> int:
    try:
        reconstruction = pycolmap.Reconstruction(str(model_dir))
        return sum(1 for image in reconstruction.images.values() if image.has_pose)
    except Exception:
        return 0


def analyze_camera_motion(paths: list[Path]) -> dict:
    """用相邻帧光流判断是否存在真实相机移动，拦截静态录屏。"""
    motions = []
    moving_pairs = 0
    checked_pairs = 0
    previous = None
    for path in paths:
        image = cv2.imread(str(path), cv2.IMREAD_GRAYSCALE)
        if image is None:
            continue
        height, width = image.shape[:2]
        scale = min(1.0, 360.0 / max(width, 1))
        if scale < 1.0:
            image = cv2.resize(
                image, (int(width * scale), int(height * scale)), interpolation=cv2.INTER_AREA
            )
        if previous is not None:
            points = cv2.goodFeaturesToTrack(
                previous, maxCorners=450, qualityLevel=0.01, minDistance=7
            )
            if points is not None and len(points) >= 20:
                tracked, status, _error = cv2.calcOpticalFlowPyrLK(
                    previous, image, points, None, winSize=(21, 21), maxLevel=3
                )
                if tracked is not None and status is not None:
                    valid = status.reshape(-1) == 1
                    if valid.sum() >= 16:
                        delta = tracked.reshape(-1, 2)[valid] - points.reshape(-1, 2)[valid]
                        magnitude = np.linalg.norm(delta, axis=1)
                        median_motion = float(np.median(magnitude))
                        motions.append(median_motion)
                        checked_pairs += 1
                        if median_motion >= 2.0:
                            moving_pairs += 1
        previous = image
    if not motions:
        return {"checked_pairs": checked_pairs, "moving_pairs": 0, "median_motion": 0.0}
    moving_ratio = moving_pairs / max(checked_pairs, 1)
    median_motion = float(np.median(motions))
    return {
        "checked_pairs": checked_pairs,
        "moving_pairs": moving_pairs,
        "moving_ratio": round(moving_ratio, 3),
        "median_motion": round(median_motion, 3),
    }


def is_static_recording(motion: dict) -> bool:
    return (
        motion["checked_pairs"] >= 5
        and motion["median_motion"] < 1.2
        and motion.get("moving_ratio", 0.0) < 0.25
    )


def mapper_failure(message: str) -> RuntimeError:
    if "No good initial image pair" in message or "failed to create sparse model" in message:
        return RuntimeError(
            "视频没有形成足够的真实三维视角变化，COLMAP 无法建立初始相机对。"
            "请围绕一个静态实体场景缓慢环绕一周拍摄，不要上传屏幕录制、聊天界面、"
            "滑动页面、静态图片或几乎不移动的视频。"
        )
    return RuntimeError(message)


def choose_best_model(search_root: Path) -> Path | None:
    if not search_root.is_dir():
        return None
    candidates = []
    for model_dir in sorted(path for path in search_root.iterdir() if path.is_dir()):
        if (model_dir / "images.bin").is_file() and (model_dir / "cameras.bin").is_file():
            candidates.append((model_image_count(model_dir), model_dir))
    if not candidates:
        return None
    candidates.sort(key=lambda item: item[0], reverse=True)
    return candidates[0][1]


def prepare(args) -> None:
    started_at = time.time()
    video = Path(args.video).resolve()
    workspace = Path(args.workspace).resolve()
    if not video.is_file():
        raise ValueError(f"视频文件不存在：{video}")
    workspace.mkdir(parents=True, exist_ok=True)
    raw_dir = workspace / "raw_frames"
    image_dir = workspace / "images"
    sparse_dir = workspace / "sparse"
    dataset_dir = workspace / "dataset"
    logs_dir = workspace / "logs"
    for directory in (raw_dir, image_dir, sparse_dir, dataset_dir, logs_dir):
        directory.mkdir(parents=True, exist_ok=True)

    duration = probe_duration(video)
    fps = 2.5
    if duration > 0:
        fps = min(2.5, max(0.5, args.max_frames / duration))
    emit(2, "extract", f"正在从视频抽取画面，预计 {duration:.1f} 秒，采样 {fps:.2f} FPS")
    run_command(
        [
            "ffmpeg",
            "-hide_banner",
            "-loglevel",
            "warning",
            "-y",
            "-i",
            str(video),
            "-vf",
            f"fps={fps:.4f},scale='min({args.max_width},iw)':-2",
            "-q:v",
            "2",
            str(raw_dir / "frame_%06d.jpg"),
        ],
        logs_dir / "01-ffmpeg.log",
        "视频抽帧",
    )

    raw_frames = sorted(raw_dir.glob("frame_*.jpg"))
    if len(raw_frames) < 8:
        raise ValueError("视频过短或无法解码，至少需要 8 张清晰画面")
    if len(raw_frames) > args.max_frames:
        positions = np.linspace(0, len(raw_frames) - 1, args.max_frames).round().astype(int)
        raw_frames = [raw_frames[index] for index in sorted(set(positions.tolist()))]

    emit(12, "filter", f"正在筛选清晰画面，共 {len(raw_frames)} 张候选")
    scored = []
    for path in raw_frames:
        image = cv2.imread(str(path), cv2.IMREAD_GRAYSCALE)
        if image is None or min(image.shape) < 160:
            continue
        score = float(cv2.Laplacian(image, cv2.CV_64F).var())
        scored.append((score, path))
    if len(scored) < 8:
        raise ValueError("有效视频画面少于 8 张")
    scores = np.array([item[0] for item in scored], dtype=np.float32)
    threshold = max(12.0, float(np.percentile(scores, 50)) * 0.32)
    kept = [item for item in scored if item[0] >= threshold]
    if len(kept) < 8:
        kept = sorted(scored, key=lambda item: item[0], reverse=True)[: min(len(scored), 12)]
        kept.sort(key=lambda item: item[1].name)
    if len(kept) > args.max_frames:
        positions = np.linspace(0, len(kept) - 1, args.max_frames).round().astype(int)
        kept = [kept[index] for index in sorted(set(positions.tolist()))]

    for old in image_dir.glob("*.jpg"):
        old.unlink()
    for index, (_score, source) in enumerate(kept, start=1):
        shutil.copy2(source, image_dir / f"frame_{index:06d}.jpg")
    motion = analyze_camera_motion([path for _score, path in kept])
    emit(
        18,
        "motion",
        f"相机移动检查：有效帧对 {motion['checked_pairs']}，明显移动帧对 {motion['moving_pairs']}",
        **motion,
    )
    if is_static_recording(motion):
        raise ValueError(
            "检测到画面几乎静止或主要只有屏幕内容变化，缺少环绕拍摄产生的三维视差。"
            "请用手机/相机围绕一个静态物体或房间缓慢移动一周后重新上传；"
            "电脑录屏、聊天窗口、滑动页面和静态图片无法生成 3D 空间。"
        )
    emit(22, "filter", f"保留 {len(kept)} 张清晰画面，开始 COLMAP 位姿估计")

    database = workspace / "colmap.db"
    if database.exists():
        database.unlink()
    for old in sparse_dir.glob("*"):
        if old.is_dir():
            shutil.rmtree(old)
        else:
            old.unlink()

    emit(28, "colmap", "COLMAP 正在提取特征")
    feature_command = [
        "colmap",
        "feature_extractor",
        "--database_path",
        str(database),
        "--image_path",
        str(image_dir),
        "--ImageReader.single_camera",
        "1",
        "--ImageReader.camera_model",
        "SIMPLE_RADIAL",
        "--SiftExtraction.use_gpu",
        "0",
        "--SiftExtraction.max_image_size",
        str(max(args.max_width, 1200)),
    ]
    if args.camera_params:
        feature_command.extend(["--ImageReader.camera_params", args.camera_params])
    run_command(
        feature_command,
        logs_dir / "02-feature-extractor.log",
        "COLMAP 特征提取",
    )
    emit(36, "colmap", "COLMAP 正在匹配连续视频帧")
    run_command(
        [
            "colmap",
            "sequential_matcher",
            "--database_path",
            str(database),
            "--SiftMatching.use_gpu",
            "0",
            "--SequentialMatching.overlap",
            str(args.sequential_overlap),
        ],
        logs_dir / "03-sequential-matcher.log",
        "COLMAP 顺序匹配",
    )
    emit(45, "colmap", "COLMAP 正在计算相机位置和稀疏点云")
    mapper_error = None
    try:
        run_command(
            [
                "colmap",
                "mapper",
                "--database_path",
                str(database),
                "--image_path",
                str(image_dir),
                "--output_path",
                str(sparse_dir),
                "--Mapper.min_num_matches",
                "15",
            ],
            logs_dir / "04-mapper.log",
            "COLMAP 稀疏重建",
        )
    except RuntimeError as error:
        mapper_error = error
    best_model = choose_best_model(sparse_dir)
    if best_model is None:
        emit(46, "colmap", "顺序匹配未得到完整模型，正在尝试全局匹配")
        run_command(
            [
                "colmap",
                "exhaustive_matcher",
                "--database_path",
                str(database),
                "--SiftMatching.use_gpu",
                "0",
            ],
            logs_dir / "03b-exhaustive-matcher.log",
            "COLMAP 全局匹配",
        )
        exhaustive_sparse = workspace / "sparse_exhaustive"
        exhaustive_sparse.mkdir(parents=True, exist_ok=True)
        try:
            run_command(
                [
                    "colmap",
                    "mapper",
                    "--database_path",
                    str(database),
                    "--image_path",
                    str(image_dir),
                    "--output_path",
                    str(exhaustive_sparse),
                    "--Mapper.min_num_matches",
                    "15",
                ],
                logs_dir / "04b-mapper-exhaustive.log",
                "COLMAP 全局稀疏重建",
            )
        except RuntimeError as error:
            mapper_error = error

    if best_model is None:
        fallback = workspace / "sparse_exhaustive"
        best_model = choose_best_model(fallback)
    if best_model is None:
        if mapper_error is not None:
            raise mapper_failure(str(mapper_error)) from mapper_error
        raise RuntimeError(
            "COLMAP 未能重建相机，请确认视频缓慢环绕同一静态场景且避免反光、运动模糊和快速变焦"
        )
    registered = model_image_count(best_model)
    if registered < max(6, int(len(kept) * args.min_registered_ratio)):
        raise RuntimeError(
            f"COLMAP 只定位了 {registered}/{len(kept)} 张画面，画面重叠不足或场景纹理太少"
        )

    emit(54, "undistort", f"已定位 {registered} 张画面，正在生成无畸变训练集")
    if dataset_dir.exists():
        shutil.rmtree(dataset_dir)
    run_command(
        [
            "colmap",
            "image_undistorter",
            "--image_path",
            str(image_dir),
            "--input_path",
            str(best_model),
            "--output_path",
            str(dataset_dir),
            "--output_type",
            "COLMAP",
            "--max_image_size",
            str(args.max_width),
        ],
        logs_dir / "05-undistorter.log",
        "COLMAP 去畸变",
    )
    result = {
        "duration_seconds": round(duration, 2),
        "sampled_fps": round(fps, 3),
        "extracted_frames": len(raw_frames),
        "kept_frames": len(kept),
        "registered_frames": registered,
        "max_width": args.max_width,
        "seconds": round(time.time() - started_at, 2),
    }
    (workspace / "prepare-result.json").write_text(
        json.dumps(result, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    emit(100, "prepared", f"相机位姿准备完成：{registered}/{len(kept)} 张画面", **result)


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description="视频到 COLMAP 3DGS 数据集")
    subparsers = parser.add_subparsers(dest="command", required=True)
    prep = subparsers.add_parser("prepare")
    prep.add_argument("--video", required=True)
    prep.add_argument("--workspace", required=True)
    prep.add_argument("--max-frames", type=int, default=80)
    prep.add_argument("--max-width", type=int, default=960)
    prep.add_argument("--sequential-overlap", type=int, default=12)
    prep.add_argument("--camera-params", default="")
    prep.add_argument("--min-registered-ratio", type=float, default=0.35)
    prep.set_defaults(func=prepare)
    return parser


if __name__ == "__main__":
    arguments = build_parser().parse_args()
    try:
        arguments.func(arguments)
    except Exception as error:
        print(f"PIPELINE_ERROR:{error}", flush=True)
        sys.exit(1)
