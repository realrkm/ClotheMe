"""Standalone Self-Hosted Virtual Try-On Worker (CUDA PyTorch GPU + Local LAN CPU CV fallback).

- On a CUDA GPU host (RunPod, Modal, LAN GPU PC): runs PyTorch/Diffusers CatVTON / IDM-VTON.
- On a CPU-only LAN machine (when CLOTHEME_ALLOW_CPU_FALLBACK=true): runs a fast, privacy-first
  computer-vision silhouette-aligned garment transfer using Pillow & NumPy so the full app works
  100% offline on a local LAN with zero cloud quotas.
"""

from __future__ import annotations

import io
import os
from collections import deque
from typing import Optional, Tuple

import numpy as np
from fastapi import FastAPI, File, Form, Header, HTTPException, Response, UploadFile
from PIL import Image, ImageEnhance, ImageFilter

MODEL_ID = os.getenv("CLOTHEME_GPU_MODEL_ID", "zhengchong/CatVTON")
WORKER_TOKEN = os.getenv("SELF_HOSTED_WORKER_TOKEN", "").strip()
ALLOW_CPU_FALLBACK = os.getenv("CLOTHEME_ALLOW_CPU_FALLBACK", "true").strip().lower() in {
    "1",
    "true",
    "yes",
}

app = FastAPI(title="ClotheMe Self-Hosted VTON Worker", version="1.1.0")
_pipeline = None


def _has_cuda() -> Tuple[bool, str]:
    try:
        import torch

        if torch.cuda.is_available():
            return True, torch.cuda.get_device_name(0)
    except ImportError:
        pass
    return False, "cpu"


def _load_gpu_pipeline():
    global _pipeline
    if _pipeline is not None:
        return _pipeline
    try:
        import torch
        from diffusers import AutoPipelineForInpainting
    except ImportError as exc:
        raise RuntimeError(
            "PyTorch/Diffusers GPU dependencies are not installed. "
            "Install requirements-gpu.txt on a CUDA-enabled host."
        ) from exc

    if not torch.cuda.is_available():
        raise RuntimeError("CUDA GPU is required for PyTorch diffusion inference.")

    _pipeline = AutoPipelineForInpainting.from_pretrained(
        MODEL_ID,
        torch_dtype=torch.float16,
    ).to("cuda")
    return _pipeline


def _extract_garment_rgba(garment_img: Image.Image) -> Image.Image:
    """Ensure garment has a clean transparent background and is tightly cropped."""
    rgba = garment_img.convert("RGBA")
    arr = np.asarray(rgba).copy()
    alpha = arr[:, :, 3]

    # If the garment is mostly opaque (no existing transparency), flood-fill remove border background
    if float((alpha < 128).mean()) < 0.08:
        rgb = arr[:, :, :3].astype(np.float32)
        h, w, _ = rgb.shape
        border = np.concatenate([rgb[0, :], rgb[h - 1, :], rgb[:, 0], rgb[:, w - 1]], axis=0)
        bg = np.median(border, axis=0)
        diff = np.linalg.norm(rgb - bg, axis=2)

        visited = np.zeros((h, w), dtype=bool)
        is_bg = np.zeros((h, w), dtype=bool)
        q: deque[Tuple[int, int]] = deque()
        thresh = 30.0
        for x in range(w):
            for y in (0, h - 1):
                if diff[y, x] <= thresh and not visited[y, x]:
                    visited[y, x] = True
                    is_bg[y, x] = True
                    q.append((y, x))
        for y in range(h):
            for x in (0, w - 1):
                if diff[y, x] <= thresh and not visited[y, x]:
                    visited[y, x] = True
                    is_bg[y, x] = True
                    q.append((y, x))
        while q:
            cy, cx = q.popleft()
            for ny, nx in ((cy - 1, cx), (cy + 1, cx), (cy, cx - 1), (cy, cx + 1)):
                if 0 <= ny < h and 0 <= nx < w and not visited[ny, nx] and diff[ny, nx] <= thresh * 1.15:
                    visited[ny, nx] = True
                    is_bg[ny, nx] = True
                    q.append((ny, nx))
        arr[is_bg, 3] = 0

    cleaned = Image.fromarray(arr, mode="RGBA")
    bbox = cleaned.getbbox()
    return cleaned.crop(bbox) if bbox else cleaned


def _estimate_person_bounds(person_rgb: Image.Image) -> Tuple[int, int, int, int]:
    """Estimate person foreground bounding box (x1, y1, x2, y2) via border contrast."""
    w, h = person_rgb.size
    small = person_rgb.resize((120, max(120, int(120 * h / max(1, w)))), Image.Resampling.BILINEAR)
    arr = np.asarray(small).astype(np.float32)
    sh, sw, _ = arr.shape
    border = np.concatenate([arr[0, :], arr[:, 0], arr[:, sw - 1]], axis=0)
    bg = np.median(border, axis=0)
    diff = np.linalg.norm(arr - bg, axis=2)
    fg = diff > max(22.0, float(np.percentile(diff, 38)))

    ys, xs = np.where(fg)
    if len(xs) < (sw * sh * 0.08):
        # Fallback to centered portrait framing
        return int(w * 0.18), int(h * 0.06), int(w * 0.82), int(h * 0.96)

    x1 = int(np.percentile(xs, 3) / sw * w)
    x2 = int(np.percentile(xs, 97) / sw * w)
    y1 = int(np.percentile(ys, 2) / sh * h)
    y2 = int(np.percentile(ys, 98) / sh * h)
    # Clamp to sensible portrait proportions
    if (x2 - x1) < w * 0.25:
        cx = (x1 + x2) // 2
        x1 = max(0, cx - int(w * 0.28))
        x2 = min(w, cx + int(w * 0.28))
    if (y2 - y1) < h * 0.40:
        y1, y2 = int(h * 0.06), int(h * 0.96)
    return x1, y1, x2, y2


def _run_local_lan_cpu_tryon(
    person_bytes: bytes,
    garment_bytes: bytes,
    slot: str,
    capture_mode: str,
) -> bytes:
    """Fast local LAN CPU computer-vision garment fitting preserving face, hair, and background."""
    person = Image.open(io.BytesIO(person_bytes)).convert("RGBA")
    pw, ph = person.size
    garment = _extract_garment_rgba(Image.open(io.BytesIO(garment_bytes)))

    px1, py1, px2, py2 = _estimate_person_bounds(person.convert("RGB"))
    body_w = max(1, px2 - px1)
    body_h = max(1, py2 - py1)
    center_x = (px1 + px2) / 2.0

    # Anatomical target box ratios relative to detected person bounds
    if capture_mode == "upper_body":
        if slot == "outerwear":
            top_r, bot_r, w_scale = 0.24, 0.94, 0.94
        else:
            top_r, bot_r, w_scale = 0.25, 0.92, 0.86
    else:
        if slot == "lower_body":
            top_r, bot_r, w_scale = 0.48, 0.93, 0.72
        elif slot == "full_body":
            top_r, bot_r, w_scale = 0.19, 0.86, 0.84
        elif slot == "outerwear":
            top_r, bot_r, w_scale = 0.18, 0.57, 0.90
        else:  # upper_body
            top_r, bot_r, w_scale = 0.19, 0.54, 0.82

    target_h = max(32, int(body_h * (bot_r - top_r)))
    target_w = max(32, int(body_w * w_scale))

    # Preserve garment proportions while fitting comfortably inside the anatomical region
    gw, gh = garment.size
    garment_aspect = gw / float(max(1, gh))
    box_aspect = target_w / float(max(1, target_h))
    if garment_aspect > box_aspect * 1.25:
        fit_w = target_w
        fit_h = max(32, int(fit_w / garment_aspect))
    else:
        fit_h = target_h
        fit_w = min(int(target_w * 1.15), max(32, int(fit_h * garment_aspect)))

    resized = garment.resize((fit_w, fit_h), Image.Resampling.LANCZOS)

    # Gently match garment luminance to the person photo's ambient lighting
    person_luma = float(np.asarray(person.convert("L")).mean())
    g_arr = np.asarray(resized)
    opaque_mask = g_arr[:, :, 3] >= 128
    if opaque_mask.any():
        garment_luma = float(np.asarray(resized.convert("L"))[opaque_mask].mean())
        if garment_luma > 10.0:
            ratio = np.clip(person_luma / garment_luma, 0.84, 1.16)
            rgb_adj = ImageEnhance.Brightness(resized.convert("RGB")).enhance(float(ratio))
            r, g, b = rgb_adj.split()
            alpha_ch = resized.split()[3].filter(ImageFilter.GaussianBlur(radius=0.8))
            resized = Image.merge("RGBA", (r, g, b, alpha_ch))

    paste_x = int(round(center_x - fit_w / 2.0))
    paste_y = int(round(py1 + body_h * top_r))

    # Subtle ambient-occlusion drop shadow behind the garment for natural depth
    shadow_alpha = resized.split()[3].point(lambda p: int(p * 0.28)).filter(ImageFilter.GaussianBlur(radius=6))
    shadow = Image.new("RGBA", resized.size, (18, 16, 14, 0))
    shadow.putalpha(shadow_alpha)

    canvas = person.copy()
    canvas.alpha_composite(shadow, dest=(max(0, paste_x), max(0, paste_y + 4)))
    canvas.alpha_composite(resized, dest=(max(0, paste_x), max(0, paste_y)))

    out = io.BytesIO()
    canvas.convert("RGB").save(out, format="PNG", optimize=True)
    return out.getvalue()


@app.get("/health")
async def worker_health() -> dict:
    cuda_available, device_name = _has_cuda()
    mode = "cuda_gpu" if cuda_available else ("local_lan_cpu" if ALLOW_CPU_FALLBACK else "gpu_unavailable")
    return {
        "status": "ok" if (cuda_available or ALLOW_CPU_FALLBACK) else "gpu_unavailable",
        "mode": mode,
        "model_id": MODEL_ID if cuda_available else "local-lan-cpu-cv-v1",
        "cuda_available": cuda_available,
        "device_name": device_name,
    }


@app.post("/infer")
async def infer(
    person_image: UploadFile = File(...),
    garment_image: UploadFile = File(...),
    slot: str = Form("upper_body"),
    category: str = Form("shirt"),
    description: str = Form(""),
    capture_mode: str = Form("full_body"),
    authorization: Optional[str] = Header(default=None),
) -> Response:
    if WORKER_TOKEN and authorization != f"Bearer {WORKER_TOKEN}":
        raise HTTPException(status_code=401, detail="Unauthorized worker token.")

    person_bytes = await person_image.read()
    garment_bytes = await garment_image.read()
    cuda_available, _ = _has_cuda()

    if cuda_available:
        try:
            pipe = _load_gpu_pipeline()
        except RuntimeError as exc:
            raise HTTPException(status_code=503, detail=str(exc)) from exc

        person = Image.open(io.BytesIO(person_bytes)).convert("RGB").resize((768, 1024))
        garment = Image.open(io.BytesIO(garment_bytes)).convert("RGB").resize((768, 1024))
        prompt = (
            f"Photorealistic virtual try-on of {description or category.replace('_', ' ')} "
            f"in {slot.replace('_', ' ')} region, preserving person identity, face, hair, skin tone, and background."
        )
        result = pipe(prompt=prompt, image=person, mask_image=garment, num_inference_steps=30).images[0]
        buf = io.BytesIO()
        result.save(buf, format="PNG")
        return Response(
            content=buf.getvalue(),
            media_type="image/png",
            headers={"X-ClotheMe-Model": MODEL_ID},
        )

    if not ALLOW_CPU_FALLBACK:
        raise HTTPException(
            status_code=503,
            detail="CUDA GPU is not available and CLOTHEME_ALLOW_CPU_FALLBACK is disabled.",
        )

    output_png = _run_local_lan_cpu_tryon(
        person_bytes=person_bytes,
        garment_bytes=garment_bytes,
        slot=slot,
        capture_mode=capture_mode,
    )
    return Response(
        content=output_png,
        media_type="image/png",
        headers={
            "X-ClotheMe-Model": "local-lan-cpu-cv-v1",
            "X-ClotheMe-Warning": (
                "Local LAN CPU mode active (no CUDA GPU on host). "
                "Using fast silhouette-aligned garment fitting; connect a CUDA GPU worker for neural fabric diffusion."
            ),
        },
    )
