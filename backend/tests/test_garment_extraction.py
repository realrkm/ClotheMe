"""Tests for multi-garment clothing detection, cutout extraction, and validation."""

import base64
import io

from fastapi.testclient import TestClient
from PIL import Image

from app.main import create_app
from tests.conftest import make_multi_garment_flatlay_png


def test_extracts_multiple_garments_with_transparent_cutouts(tmp_settings):
    app = create_app(settings=tmp_settings)
    flatlay = make_multi_garment_flatlay_png()

    with TestClient(app) as client:
        resp = client.post(
            "/api/v1/garments/extract",
            files={"image": ("flatlay.png", flatlay, "image/png")},
        )
        assert resp.status_code == 200
        data = resp.json()
        assert data["item_count"] == 3
        assert len(data["items"]) == 3

        for item in data["items"]:
            assert item["garment_id"].startswith("gar_")
            assert len(item["dominant_colors"]) >= 1
            assert item["dominant_colors"][0].startswith("#")
            png_bytes = base64.b64decode(item["cutout_png_base64"])
            img = Image.open(io.BytesIO(png_bytes))
            assert img.mode == "RGBA"
            assert img.width == item["width"]
            assert img.height == item["height"]


def test_extract_rejects_corrupted_image(tmp_settings):
    app = create_app(settings=tmp_settings)
    with TestClient(app) as client:
        resp = client.post(
            "/api/v1/garments/extract",
            files={"image": ("bad.png", b"not-an-image", "image/png")},
        )
        assert resp.status_code == 400
