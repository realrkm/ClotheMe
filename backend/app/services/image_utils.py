"""Image preprocessing, validation, dominant color extraction, and encoding helpers."""

from __future__ import annotations

import base64
import io
from typing import List, Tuple

import numpy as np
from PIL import Image, ImageEnhance, ImageOps

SUPPORTED_FORMATS = {"JPEG", "JPG", "PNG", "WEBP"}


def load_image_from_bytes(data: bytes, max_bytes: int = 15 * 1024 * 1024) -> Image.Image:
    """Validate and load an image with EXIF auto-orientation."""
    if not data:
        raise ValueError("Empty image payload.")
    if len(data) > max_bytes:
        raise ValueError(f"Image exceeds maximum allowed size of {max_bytes // (1024 * 1024)} MB.")
    try:
        img = Image.open(io.BytesIO(data))
        img.load()
    except Exception as exc:
        raise ValueError(f"Invalid or corrupted image file: {exc}") from exc

    fmt = (img.format or "PNG").upper()
    if fmt not in SUPPORTED_FORMATS:
        raise ValueError(f"Unsupported image format '{fmt}'. Use JPEG, PNG, or WEBP.")

    return ImageOps.exif_transpose(img)


def resize_max_side(image: Image.Image, max_side: int = 1024) -> Image.Image:
    """Resize image proportionally so its largest dimension is at most max_side."""
    w, h = image.size
    if max(w, h) <= max_side:
        return image
    scale = max_side / float(max(w, h))
    new_size = (max(1, int(round(w * scale))), max(1, int(round(h * scale))))
    return image.resize(new_size, Image.Resampling.LANCZOS)


def to_png_bytes(image: Image.Image) -> bytes:
    buf = io.BytesIO()
    image.save(buf, format="PNG", optimize=True)
    return buf.getvalue()


def to_jpeg_bytes(image: Image.Image, quality: int = 92) -> bytes:
    rgb = image.convert("RGB")
    buf = io.BytesIO()
    rgb.save(buf, format="JPEG", quality=quality, optimize=True)
    return buf.getvalue()


def to_data_uri(image_bytes: bytes, mime_type: str = "image/png") -> str:
    encoded = base64.b64encode(image_bytes).decode("ascii")
    return f"data:{mime_type};base64,{encoded}"


def extract_dominant_colors(image: Image.Image, top_k: int = 3) -> List[str]:
    """Extract top_k dominant hex colors from opaque pixels of an image."""
    rgba = image.convert("RGBA")
    small = rgba.copy()
    small.thumbnail((96, 96))
    arr = np.asarray(small)
    alpha = arr[:, :, 3]
    opaque = arr[alpha >= 128][:, :3]
    if len(opaque) == 0:
        opaque = arr.reshape(-1, 4)[:, :3]

    # Quantize to 24-level buckets per channel to group similar fabric tones cleanly
    quantized = (opaque // 16) * 16 + 8
    quantized = np.clip(quantized, 0, 255)
    colors, counts = np.unique(quantized, axis=0, return_counts=True)
    order = np.argsort(-counts)

    selected: List[Tuple[int, int, int]] = []
    for idx in order:
        rgb = tuple(int(c) for c in colors[idx])
        # Keep colors perceptually distinct (Euclidean RGB distance >= 42)
        if all(
            ((rgb[0] - s[0]) ** 2 + (rgb[1] - s[1]) ** 2 + (rgb[2] - s[2]) ** 2) >= 42**2
            for s in selected
        ):
            selected.append(rgb)
        if len(selected) >= top_k:
            break

    return [f"#{r:02X}{g:02X}{b:02X}" for r, g, b in selected]


def enhance_tryon_output(image_bytes: bytes) -> bytes:
    """Apply gentle, identity-preserving sharpness and contrast finishing to VTON output."""
    img = Image.open(io.BytesIO(image_bytes)).convert("RGB")
    img = ImageEnhance.Sharpness(img).enhance(1.06)
    return to_png_bytes(img)
