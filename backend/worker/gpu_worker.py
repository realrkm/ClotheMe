"""Standalone PyTorch/Diffusers GPU inference worker for self-hosted CatVTON / IDM-VTON.

Deploy this worker on a CUDA GPU host (RunPod, Modal, AWS g5, GCP L4/A100) and set
SELF_HOSTED_WORKER_URL in the main ClotheMe FastAPI backend.
"""

from __future__ import annotations

import io
import os
from typing import Optional

from fastapi import FastAPI, File, Form, Header, HTTPException, Response, UploadFile
from PIL import Image

MODEL_ID = os.getenv("CLOTHEME_GPU_MODEL_ID", "zhengchong/CatVTON")
WORKER_TOKEN = os.getenv("SELF_HOSTED_WORKER_TOKEN", "").strip()

app = FastAPI(title="ClotheMe Self-Hosted PyTorch VTON Worker", version="1.0.0")
_pipeline = None


def _load_pipeline():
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
        raise RuntimeError("CUDA GPU is required for self-hosted VTON inference.")

    dtype = torch.float16
    _pipeline = AutoPipelineForInpainting.from_pretrained(
        MODEL_ID,
        torch_dtype=dtype,
    ).to("cuda")
    return _pipeline


@app.get("/health")
async def worker_health() -> dict:
    cuda_available = False
    device_name = "none"
    try:
        import torch

        cuda_available = torch.cuda.is_available()
        if cuda_available:
            device_name = torch.cuda.get_device_name(0)
    except ImportError:
        pass
    return {
        "status": "ok" if cuda_available else "gpu_unavailable",
        "model_id": MODEL_ID,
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

    try:
        pipe = _load_pipeline()
    except RuntimeError as exc:
        raise HTTPException(status_code=503, detail=str(exc)) from exc

    person = Image.open(io.BytesIO(await person_image.read())).convert("RGB").resize((768, 1024))
    garment = Image.open(io.BytesIO(await garment_image.read())).convert("RGB").resize((768, 1024))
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
