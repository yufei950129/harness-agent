#!/usr/bin/env python3
"""从 COLMAP 数据集训练 3DGS 并导出 Spark 可读取的 SPLAT 文件。"""

from __future__ import annotations

import argparse
import json
import math
import os
import random
import time
from pathlib import Path

import cv2
import numpy as np
import pycolmap
import torch
import torch.nn.functional as F
from gsplat import MCMCStrategy, export_splats, rasterization
from scipy.spatial import cKDTree


def emit(percent: float, stage: str, message: str, **details) -> None:
    payload = {
        "percent": round(max(0.0, min(100.0, percent)), 2),
        "stage": stage,
        "message": message,
        **details,
    }
    print("PROGRESS:" + json.dumps(payload, ensure_ascii=False), flush=True)


def load_colmap_dataset(dataset: Path):
    sparse = dataset / "sparse" / "0"
    if not sparse.is_dir():
        sparse = dataset / "sparse"
    reconstruction = pycolmap.Reconstruction(str(sparse))
    if not reconstruction.images:
        raise ValueError("COLMAP 未得到有效相机")

    image_dir = dataset / "images"
    names = []
    image_paths = []
    camtoworlds = []
    intrinsics = []
    sizes = []
    for image in sorted(reconstruction.images.values(), key=lambda item: item.name):
        if not image.has_pose:
            continue
        world_to_camera = np.asarray(image.cam_from_world().matrix(), dtype=np.float32)
        if world_to_camera.shape == (3, 4):
            world_to_camera = np.vstack(
                [world_to_camera, np.array([[0.0, 0.0, 0.0, 1.0]], dtype=np.float32)]
            )
        camera = reconstruction.cameras[image.camera_id]
        k = np.array(
            [
                [camera.focal_length_x, 0.0, camera.principal_point_x],
                [0.0, camera.focal_length_y, camera.principal_point_y],
                [0.0, 0.0, 1.0],
            ],
            dtype=np.float32,
        )
        path = image_dir / image.name
        if not path.is_file():
            continue
        names.append(image.name)
        image_paths.append(path)
        camtoworlds.append(np.linalg.inv(world_to_camera).astype(np.float32))
        intrinsics.append(k)
        sizes.append((int(camera.width), int(camera.height)))

    if len(image_paths) < 5:
        raise ValueError("可用于训练的 COLMAP 图像少于 5 张")

    point_values = list(reconstruction.points3D.values())
    points = np.asarray([point.xyz for point in point_values], dtype=np.float32).reshape(-1, 3)
    colors = np.asarray([point.color for point in point_values], dtype=np.uint8).reshape(-1, 3)
    if len(points) < 32:
        raise ValueError("COLMAP 稀疏点云过少，无法初始化 3DGS")

    camtoworlds = np.stack(camtoworlds, axis=0)
    camera_centers = camtoworlds[:, :3, 3]
    center = camera_centers.mean(axis=0)
    radius = float(np.linalg.norm(camera_centers - center, axis=1).max())
    scale = 1.0 / max(radius, 1e-4)
    points = (points - center) * scale
    camtoworlds[:, :3, 3] = (camtoworlds[:, :3, 3] - center) * scale

    # 远离相机轨迹的离群点会显著增加显存和排序开销。
    valid = np.linalg.norm(points, axis=1) < 2.8
    if valid.sum() >= 64:
        points = points[valid]
        colors = colors[valid]

    return names, image_paths, camtoworlds, intrinsics, sizes, points, colors


def rgb_to_sh(rgb: torch.Tensor) -> torch.Tensor:
    return (rgb - 0.5) / 0.28209479177387814


def create_splats(points: torch.Tensor, colors: torch.Tensor, sh_degree: int, device: str):
    count = points.shape[0]
    tree = cKDTree(points.cpu().numpy())
    k = min(4, count)
    distances, _ = tree.query(points.cpu().numpy(), k=k)
    if k == 1:
        average_distance = np.full((count,), 0.02, dtype=np.float32)
    else:
        average_distance = np.sqrt((distances[:, 1:] ** 2).mean(axis=1)).astype(np.float32)
    average_distance = np.clip(average_distance, 0.002, 0.12)

    log_scales = torch.from_numpy(np.log(average_distance)).unsqueeze(-1).repeat(1, 3)
    quats = torch.tensor([1.0, 0.0, 0.0, 0.0]).repeat(count, 1)
    opacities = torch.full((count,), math.log(0.1 / 0.9), dtype=torch.float32)
    sh0 = rgb_to_sh(colors).unsqueeze(1)
    sh_n = torch.zeros((count, (sh_degree + 1) ** 2 - 1, 3), dtype=torch.float32)

    splats = torch.nn.ParameterDict(
        {
            "means": torch.nn.Parameter(points),
            "scales": torch.nn.Parameter(log_scales),
            "quats": torch.nn.Parameter(quats),
            "opacities": torch.nn.Parameter(opacities),
            "sh0": torch.nn.Parameter(sh0),
            "shN": torch.nn.Parameter(sh_n),
        }
    ).to(device)
    return splats


def create_optimizers(splats: torch.nn.ParameterDict):
    learning_rates = {
        "means": 1.6e-4,
        "scales": 5e-3,
        "quats": 1e-3,
        "opacities": 5e-2,
        "sh0": 2.5e-3,
        "shN": 2.5e-3 / 20.0,
    }
    optimizers = {
        name: torch.optim.Adam(
            [{"params": splats[name], "lr": learning_rates[name], "name": name}],
            eps=1e-15,
            betas=(0.9, 0.999),
        )
        for name in learning_rates
    }
    return optimizers


def ssim_loss(rendered: torch.Tensor, target: torch.Tensor) -> torch.Tensor:
    c1 = 0.01**2
    c2 = 0.03**2
    mean_x = F.avg_pool2d(rendered, 11, stride=1, padding=5)
    mean_y = F.avg_pool2d(target, 11, stride=1, padding=5)
    var_x = F.avg_pool2d(rendered * rendered, 11, stride=1, padding=5) - mean_x * mean_x
    var_y = F.avg_pool2d(target * target, 11, stride=1, padding=5) - mean_y * mean_y
    cov = F.avg_pool2d(rendered * target, 11, stride=1, padding=5) - mean_x * mean_y
    ssim = ((2 * mean_x * mean_y + c1) * (2 * cov + c2)) / (
        (mean_x * mean_x + mean_y * mean_y + c1)
        * (var_x + var_y + c2)
    )
    return 1.0 - ssim.mean()


def load_image(path: Path, width: int | None, height: int | None) -> torch.Tensor:
    image = cv2.imread(str(path), cv2.IMREAD_COLOR)
    if image is None:
        raise ValueError(f"无法读取训练图像：{path}")
    image = cv2.cvtColor(image, cv2.COLOR_BGR2RGB)
    if width and height and (image.shape[1] != width or image.shape[0] != height):
        image = cv2.resize(image, (width, height), interpolation=cv2.INTER_AREA)
    return torch.from_numpy(image).float() / 255.0


def train(args) -> None:
    torch.manual_seed(42)
    np.random.seed(42)
    random.seed(42)
    torch.backends.cuda.matmul.allow_tf32 = True
    device = "cuda"
    if not torch.cuda.is_available():
        raise RuntimeError("当前训练环境没有可用的 CUDA GPU")
    torch.cuda.set_device(0)
    started_at = time.time()

    emit(0, "load", "正在读取 COLMAP 相机和稀疏点云")
    names, image_paths, camtoworlds_np, intrinsics, sizes, points_np, colors_np = (
        load_colmap_dataset(Path(args.dataset))
    )
    rng = np.random.default_rng(42)
    if len(points_np) > args.max_points:
        selected = rng.choice(len(points_np), args.max_points, replace=False)
        points_np = points_np[selected]
        colors_np = colors_np[selected]

    points = torch.from_numpy(points_np).float()
    colors = torch.from_numpy(colors_np.astype(np.float32) / 255.0).float()
    splats = create_splats(points, colors, args.sh_degree, device)
    optimizers = create_optimizers(splats)
    strategy = MCMCStrategy(
        cap_max=args.max_splats,
        refine_start_iter=min(250, max(50, args.steps // 6)),
        refine_stop_iter=max(300, args.steps - max(150, args.steps // 6)),
        refine_every=100,
        verbose=False,
    )
    strategy.check_sanity(splats, optimizers)
    strategy_state = strategy.initialize_state()
    means_scheduler = torch.optim.lr_scheduler.ExponentialLR(
        optimizers["means"], gamma=0.01 ** (1.0 / max(1, args.steps))
    )

    camtoworlds = torch.from_numpy(camtoworlds_np).to(device)
    viewmats = torch.linalg.inv(camtoworlds)
    ks = torch.from_numpy(np.stack(intrinsics, axis=0)).to(device)
    width, height = sizes[0]
    emit(
        2,
        "train",
        f"开始训练：{len(image_paths)} 张图像，{len(splats['means'])} 个初始高斯",
        images=len(image_paths),
        initial_splats=len(splats["means"]),
    )

    indices = list(range(len(image_paths)))
    cursor = 0
    random.shuffle(indices)
    order = np.random.default_rng(7).permutation(len(image_paths))
    for step in range(args.steps):
        if cursor >= len(order):
            order = np.random.default_rng(step + 7).permutation(len(image_paths))
            cursor = 0
        image_index = int(order[cursor])
        cursor += 1
        pixels = load_image(image_paths[image_index], width, height).unsqueeze(0).to(device)
        target = pixels.permute(0, 3, 1, 2)
        sh_degree = min(step // max(1, args.steps // max(1, args.sh_degree)), args.sh_degree)
        means = splats["means"]
        quats = F.normalize(splats["quats"], dim=-1)
        scales = torch.exp(splats["scales"]).clamp(1e-5, 0.5)
        opacities = torch.sigmoid(splats["opacities"])
        sh = torch.cat([splats["sh0"], splats["shN"]], dim=1)
        rendered, alphas, info = rasterization(
            means=means,
            quats=quats,
            scales=scales,
            opacities=opacities,
            colors=sh,
            viewmats=viewmats[image_index : image_index + 1],
            Ks=ks[image_index : image_index + 1],
            width=width,
            height=height,
            near_plane=0.01,
            far_plane=100.0,
            sh_degree=sh_degree,
            packed=True,
        )
        rendered_chw = rendered.permute(0, 3, 1, 2)
        l1 = F.l1_loss(rendered, pixels)
        ssim = ssim_loss(rendered_chw, target)
        loss = l1 * 0.8 + ssim * 0.2
        loss.backward()
        for optimizer in optimizers.values():
            optimizer.step()
            optimizer.zero_grad(set_to_none=True)
        means_scheduler.step()
        strategy.step_post_backward(
            params=splats,
            optimizers=optimizers,
            state=strategy_state,
            step=step,
            info=info,
            lr=means_scheduler.get_last_lr()[0],
        )

        if step == 0 or (step + 1) % args.log_every == 0 or step == args.steps - 1:
            percent = 3 + 92 * (step + 1) / args.steps
            emit(
                percent,
                "train",
                f"训练中 {step + 1}/{args.steps}，loss={loss.item():.4f}，高斯 {len(splats['means'])}",
                step=step + 1,
                steps=args.steps,
                loss=round(float(loss.item()), 5),
                splats=len(splats["means"]),
                gpu_mb=round(torch.cuda.max_memory_allocated() / 1024 / 1024, 1),
            )
        if (step + 1) % 250 == 0:
            torch.cuda.empty_cache()

    emit(97, "export", "正在导出 SPLAT 场景")
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    quats = F.normalize(splats["quats"], dim=-1)
    scales = splats["scales"].clamp(-12.0, 2.0)
    opacities = splats["opacities"].clamp(-12.0, 12.0)
    export_splats(
        means=splats["means"],
        scales=scales,
        quats=quats,
        opacities=opacities,
        sh0=splats["sh0"],
        shN=splats["shN"],
        format="splat",
        save_to=str(output),
    )
    elapsed = time.time() - started_at
    emit(
        100,
        "done",
        f"3DGS 训练完成，用时 {elapsed:.1f} 秒",
        splats=len(splats["means"]),
        seconds=round(elapsed, 2),
        output_bytes=output.stat().st_size,
    )
    print(
        "TRAINED:"
        + json.dumps(
            {
                "splats": len(splats["means"]),
                "seconds": round(elapsed, 2),
                "output_bytes": output.stat().st_size,
                "images": len(image_paths),
            },
            ensure_ascii=False,
        ),
        flush=True,
    )


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description="训练 3D Gaussian Splatting 场景")
    parser.add_argument("--dataset", required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("--steps", type=int, default=1200)
    parser.add_argument("--max-points", type=int, default=30000)
    parser.add_argument("--max-splats", type=int, default=80000)
    parser.add_argument("--sh-degree", type=int, default=1, choices=[0, 1, 2, 3])
    parser.add_argument("--log-every", type=int, default=25)
    return parser


if __name__ == "__main__":
    train(build_parser().parse_args())
