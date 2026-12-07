"""Multi-garment clothing detection, segmentation, background removal, and classification."""

from __future__ import annotations

import base64
import time
import uuid
from collections import deque
from typing import List, Tuple

import numpy as np
from PIL import Image

from app.models.schemas import (
    CATEGORY_TO_SLOT,
    BoundingBox,
    ClothingCategory,
    ExtractedGarment,
    GarmentExtractionResponse,
)
from app.services.image_utils import (
    extract_dominant_colors,
    load_image_from_bytes,
    resize_max_side,
    to_png_bytes,
)

# Color-name lookup for human-friendly suggested item names
_NAMED_COLORS = [
    ("Black", (25, 25, 25)),
    ("Charcoal", (65, 68, 72)),
    ("White", (240, 240, 240)),
    ("Ivory", (235, 228, 212)),
    ("Beige", (208, 190, 162)),
    ("Navy", (28, 45, 82)),
    ("Blue", (52, 108, 178)),
    ("Red", (178, 42, 46)),
    ("Burgundy", (112, 28, 44)),
    ("Green", (48, 118, 72)),
    ("Olive", (105, 112, 62)),
    ("Brown", (118, 78, 52)),
    ("Grey", (142, 145, 150)),
    ("Yellow", (218, 182, 58)),
    ("Pink", (212, 134, 154)),
    ("Purple", (112, 68, 145)),
]


def _closest_color_name(hex_color: str) -> str:
    hex_color = hex_color.lstrip("#")
    r, g, b = int(hex_color[0:2], 16), int(hex_color[2:4], 16), int(hex_color[4:6], 16)
    best_name = "Classic"
    best_dist = 10**9
    for name, (cr, cg, cb) in _NAMED_COLORS:
        dist = (r - cr) ** 2 + (g - cg) ** 2 + (b - cb) ** 2
        if dist < best_dist:
            best_dist = dist
            best_name = name
    return best_name


def _estimate_background_color(rgb: np.ndarray) -> np.ndarray:
    """Estimate background color from the four corners and border strips."""
    h, w, _ = rgb.shape
    border = np.concatenate(
        [
            rgb[0, :, :],
            rgb[h - 1, :, :],
            rgb[:, 0, :],
            rgb[:, w - 1, :],
        ],
        axis=0,
    )
    return np.median(border, axis=0)


def _compute_foreground_mask(rgb: np.ndarray, threshold: float = 28.0) -> np.ndarray:
    """Create a binary foreground mask via border-seeded color distance flood fill."""
    h, w, _ = rgb.shape
    bg = _estimate_background_color(rgb).astype(np.float32)
    diff = np.linalg.norm(rgb.astype(np.float32) - bg, axis=2)

    # Border-connected pixels close to background color are marked background
    visited = np.zeros((h, w), dtype=bool)
    is_bg = np.zeros((h, w), dtype=bool)
    q: deque[Tuple[int, int]] = deque()

    for x in range(w):
        for y in (0, h - 1):
            if diff[y, x] <= threshold and not visited[y, x]:
                visited[y, x] = True
                is_bg[y, x] = True
                q.append((y, x))
    for y in range(h):
        for x in (0, w - 1):
            if diff[y, x] <= threshold and not visited[y, x]:
                visited[y, x] = True
                is_bg[y, x] = True
                q.append((y, x))

    while q:
        cy, cx = q.popleft()
        for ny, nx in ((cy - 1, cx), (cy + 1, cx), (cy, cx - 1), (cy, cx + 1)):
            if 0 <= ny < h and 0 <= nx < w and not visited[ny, nx]:
                if diff[ny, nx] <= threshold * 1.15:
                    visited[ny, nx] = True
                    is_bg[ny, nx] = True
                    q.append((ny, nx))

    fg = ~is_bg
    # If flood fill left almost everything as foreground (complex background), fall back to center salience
    fg_ratio = float(fg.mean())
    if fg_ratio > 0.94 or fg_ratio < 0.02:
        fg = diff > max(18.0, float(np.percentile(diff, 35)))
    return fg


def _find_connected_components(mask: np.ndarray, min_area: int) -> List[Tuple[int, int, int, int, np.ndarray]]:
    """Find distinct foreground bounding boxes and masks on a downsampled grid."""
    h, w = mask.shape
    visited = np.zeros((h, w), dtype=bool)
    components: List[Tuple[int, int, int, int, np.ndarray]] = []

    for y in range(h):
        for x in range(w):
            if mask[y, x] and not visited[y, x]:
                q: deque[Tuple[int, int]] = deque([(y, x)])
                visited[y, x] = True
                pixels: List[Tuple[int, int]] = []
                min_y, max_y, min_x, max_x = y, y, x, x
                while q:
                    cy, cx = q.popleft()
                    pixels.append((cy, cx))
                    if cy < min_y:
                        min_y = cy
                    if cy > max_y:
                        max_y = cy
                    if cx < min_x:
                        min_x = cx
                    if cx > max_x:
                        max_x = cx
                    for ny, nx in ((cy - 1, cx), (cy + 1, cx), (cy, cx - 1), (cy, cx + 1)):
                        if 0 <= ny < h and 0 <= nx < w and mask[ny, nx] and not visited[ny, nx]:
                            visited[ny, nx] = True
                            q.append((ny, nx))

                if len(pixels) >= min_area:
                    comp_mask = np.zeros((max_y - min_y + 1, max_x - min_x + 1), dtype=bool)
                    for py, px in pixels:
                        comp_mask[py - min_y, px - min_x] = True
                    components.append((min_x, min_y, max_x + 1, max_y + 1, comp_mask))

    # Sort left-to-right, top-to-bottom
    components.sort(key=lambda c: (c[1] // max(1, h // 4), c[0]))
    return components


def _classify_region(
    aspect_ratio: float,
    rel_y_center: float,
    rel_area: float,
    is_multi_item: bool,
) -> Tuple[ClothingCategory, float]:
    """Heuristic garment category classification from geometry & spatial layout."""
    if is_multi_item:
        if rel_y_center > 0.78 and aspect_ratio >= 0.75 and rel_area < 0.14:
            return ClothingCategory.SHOES, 0.76
        if rel_y_center > 0.55 and aspect_ratio < 0.82:
            return ClothingCategory.TROUSERS, 0.79
        if aspect_ratio < 0.55 and rel_area > 0.20:
            return ClothingCategory.DRESS, 0.77
        if rel_y_center < 0.45 and aspect_ratio >= 0.85:
            return ClothingCategory.SHIRT, 0.81
        if aspect_ratio >= 1.15 and rel_area < 0.15:
            return ClothingCategory.SHORTS, 0.74
        return ClothingCategory.JACKET, 0.75

    # Single-garment classification
    if aspect_ratio < 0.58:
        return ClothingCategory.DRESS, 0.80
    if aspect_ratio < 0.78:
        return ClothingCategory.TROUSERS, 0.78
    if aspect_ratio > 1.35:
        return ClothingCategory.SHOES, 0.74
    return ClothingCategory.TSHIRT, 0.82


def _human_category_label(cat: ClothingCategory) -> str:
    return cat.value.replace("_", " ").title()


class GarmentExtractorService:
    """Extracts individual transparent-background garments from a single image."""

    def __init__(self, max_upload_bytes: int = 15 * 1024 * 1024) -> None:
        self.max_upload_bytes = max_upload_bytes

    def extract(self, image_bytes: bytes, max_items: int = 8) -> GarmentExtractionResponse:
        start = time.perf_counter()
        original = load_image_from_bytes(image_bytes, max_bytes=self.max_upload_bytes)
        work = resize_max_side(original.convert("RGBA"), max_side=1024)
        orig_w, orig_h = work.size

        # Downsample for fast connected-component foreground detection
        grid_max = 160
        scale = min(1.0, grid_max / float(max(orig_w, orig_h)))
        grid_w = max(16, int(round(orig_w * scale)))
        grid_h = max(16, int(round(orig_h * scale)))

        small_rgb = np.asarray(work.convert("RGB").resize((grid_w, grid_h), Image.Resampling.BILINEAR))
        fg_mask = _compute_foreground_mask(small_rgb)
        min_area = max(25, int(grid_w * grid_h * 0.015))
        components = _find_connected_components(fg_mask, min_area=min_area)[:max_items]

        # Guarantee at least one item if the image has a busy background
        if not components:
            full_mask = np.ones((grid_h, grid_w), dtype=bool)
            components = [(0, 0, grid_w, grid_h, full_mask)]

        is_multi = len(components) > 1
        extracted: List[ExtractedGarment] = []

        for gx1, gy1, gx2, gy2, comp_mask in components:
            # Map back to working resolution with small padding
            pad_x = max(4, int(orig_w * 0.015))
            pad_y = max(4, int(orig_h * 0.015))
            x1 = max(0, int(gx1 / scale) - pad_x)
            y1 = max(0, int(gy1 / scale) - pad_y)
            x2 = min(orig_w, int(gx2 / scale) + pad_x)
            y2 = min(orig_h, int(gy2 / scale) + pad_y)

            crop = work.crop((x1, y1, x2, y2)).convert("RGBA")
            cw, ch = crop.size
            if cw < 8 or ch < 8:
                continue

            # Upscale component mask smoothly onto the cropped alpha channel
            mask_img = Image.fromarray((comp_mask.astype(np.uint8) * 255), mode="L").resize(
                (cw, ch), Image.Resampling.BILINEAR
            )
            crop_arr = np.asarray(crop).copy()
            # Combine existing alpha (if PNG already transparent) with foreground mask
            existing_alpha = crop_arr[:, :, 3]
            new_alpha = np.minimum(existing_alpha, np.asarray(mask_img))
            crop_arr[:, :, 3] = new_alpha
            cutout = Image.fromarray(crop_arr, mode="RGBA")

            colors = extract_dominant_colors(cutout, top_k=3)
            aspect_ratio = cw / float(max(1, ch))
            rel_y_center = ((y1 + y2) / 2.0) / float(orig_h)
            rel_area = (cw * ch) / float(orig_w * orig_h)
            category, confidence = _classify_region(aspect_ratio, rel_y_center, rel_area, is_multi)
            color_prefix = _closest_color_name(colors[0]) if colors else "Classic"
            suggested_name = f"{color_prefix} {_human_category_label(category)}"

            png_bytes = to_png_bytes(cutout)
            extracted.append(
                ExtractedGarment(
                    garment_id=f"gar_{uuid.uuid4().hex[:10]}",
                    suggested_name=suggested_name,
                    category=category,
                    slot=CATEGORY_TO_SLOT[category],
                    confidence=confidence,
                    bounding_box=BoundingBox(
                        x=round(x1 / float(orig_w), 4),
                        y=round(y1 / float(orig_h), 4),
                        width=round(cw / float(orig_w), 4),
                        height=round(ch / float(orig_h), 4),
                    ),
                    dominant_colors=colors,
                    cutout_png_base64=base64.b64encode(png_bytes).decode("ascii"),
                    width=cw,
                    height=ch,
                )
            )

        elapsed_ms = int((time.perf_counter() - start) * 1000)
        return GarmentExtractionResponse(
            extraction_id=f"ext_{uuid.uuid4().hex[:10]}",
            extractor_backend="clotheme_cv_flood_segmentation_v1",
            item_count=len(extracted),
            items=extracted,
            processing_ms=elapsed_ms,
        )
