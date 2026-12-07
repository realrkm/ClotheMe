"""Pytest fixtures and synthetic test image helpers."""

from __future__ import annotations

import io
from typing import List, Optional

import pytest
from PIL import Image, ImageDraw

from app.config import Settings
from app.models.schemas import VtonSlot
from app.providers.base import VtonPassRequest, VtonPassResult, VtonProvider


def make_solid_png(width: int = 256, height: int = 384, color=(60, 110, 180)) -> bytes:
    img = Image.new("RGB", (width, height), color)
    buf = io.BytesIO()
    img.save(buf, format="PNG")
    return buf.getvalue()


def make_multi_garment_flatlay_png() -> bytes:
    """Create a clean 600x600 flat-lay containing 3 distinct clothing regions on white."""
    img = Image.new("RGB", (600, 600), (248, 248, 248))
    draw = ImageDraw.Draw(img)
    # Top (navy shirt upper-left)
    draw.rectangle([50, 40, 260, 230], fill=(28, 52, 108))
    # Trousers (khaki lower-left)
    draw.rectangle([70, 290, 240, 560], fill=(165, 138, 96))
    # Jacket (burgundy upper-right)
    draw.rectangle([330, 50, 550, 300], fill=(122, 34, 48))
    buf = io.BytesIO()
    img.save(buf, format="PNG")
    return buf.getvalue()


class RecordingTestProvider(VtonProvider):
    """Test-only provider that records exact pass ordering and returns valid PNG bytes."""

    name = "test_provider"
    display_name = "Test Recording Provider"
    supported_slots = [
        VtonSlot.UPPER_BODY,
        VtonSlot.LOWER_BODY,
        VtonSlot.OUTERWEAR,
        VtonSlot.FULL_BODY,
    ]

    def __init__(self) -> None:
        self.recorded_requests: List[VtonPassRequest] = []

    def missing_configuration(self) -> List[str]:
        return []

    async def generate_single_pass(
        self,
        request: VtonPassRequest,
        cancel_event: Optional[object] = None,
    ) -> VtonPassResult:
        self.recorded_requests.append(request)
        return VtonPassResult(
            image_bytes=make_solid_png(384, 512, color=(90, 130, 160)),
            provider_name=self.name,
            model_used="test-vton-v1",
        )


@pytest.fixture
def tmp_settings(tmp_path) -> Settings:
    return Settings(
        app_env="test",
        ephemeral_storage_dir=tmp_path / "ephemeral",
        ephemeral_ttl_seconds=60,
        vton_default_provider="fal",
        fal_key="",
        replicate_api_token="",
        self_hosted_worker_url="",
        api_keys="",
    )
