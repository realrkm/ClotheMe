"""Fal.ai Virtual Try-On provider adapter (fal-ai/fashn/tryon & fal-ai/cat-vton)."""

from __future__ import annotations

import asyncio
import time
from typing import List, Optional

import httpx

from app.config import Settings
from app.models.schemas import VtonSlot
from app.providers.base import (
    ProviderError,
    ProviderNotConfiguredError,
    VtonPassRequest,
    VtonPassResult,
    VtonProvider,
)
from app.services.image_utils import to_data_uri

_SLOT_TO_FASHN_CATEGORY = {
    VtonSlot.UPPER_BODY: "tops",
    VtonSlot.OUTERWEAR: "tops",
    VtonSlot.LOWER_BODY: "bottoms",
    VtonSlot.FULL_BODY: "one-pieces",
}


class FalVtonProvider(VtonProvider):
    name = "fal"
    display_name = "Fal.ai (FASHN / CatVTON)"
    supported_slots = [
        VtonSlot.UPPER_BODY,
        VtonSlot.LOWER_BODY,
        VtonSlot.OUTERWEAR,
        VtonSlot.FULL_BODY,
    ]
    notes = (
        "Default hosted VTON provider using Fal.ai async queue (fal-ai/fashn/tryon/v1.5). "
        "Preserves identity and garment details with low latency."
    )

    def __init__(
        self,
        settings: Settings,
        http_client: Optional[httpx.AsyncClient] = None,
    ) -> None:
        self.settings = settings
        self._external_client = http_client

    def missing_configuration(self) -> List[str]:
        return [] if self.settings.fal_key.strip() else ["FAL_KEY"]

    async def generate_single_pass(
        self,
        request: VtonPassRequest,
        cancel_event: Optional[asyncio.Event] = None,
    ) -> VtonPassResult:
        if not self.is_configured:
            raise ProviderNotConfiguredError(self.name, self.missing_configuration())

        fashn_cat = _SLOT_TO_FASHN_CATEGORY.get(request.slot)
        if fashn_cat is None:
            raise ProviderError(f"Fal.ai provider does not natively support slot '{request.slot.value}'.")

        model_id = self.settings.fal_fashn_model
        submit_url = f"https://queue.fal.run/{model_id}"
        headers = {
            "Authorization": f"Key {self.settings.fal_key.strip()}",
            "Content-Type": "application/json",
        }
        payload = {
            "model_image": to_data_uri(request.person_image_bytes, "image/png"),
            "garment_image": to_data_uri(request.garment_image_bytes, "image/png"),
            "category": fashn_cat,
            "mode": "quality",
            "garment_photo_type": "auto",
            "restore_background": True,
            "restore_clothes": True,
        }

        own_client = self._external_client is None
        client = self._external_client or httpx.AsyncClient(timeout=60.0)
        try:
            submit_resp = await client.post(submit_url, json=payload, headers=headers)
            if submit_resp.status_code >= 400:
                raise ProviderError(
                    f"Fal.ai submit failed ({submit_resp.status_code}): {submit_resp.text[:300]}"
                )
            submit_data = submit_resp.json()

            # Support both synchronous response and async queue response
            image_url = self._extract_image_url(submit_data)
            if not image_url:
                status_url = submit_data.get("status_url")
                response_url = submit_data.get("response_url")
                if not status_url or not response_url:
                    raise ProviderError("Fal.ai response missing status_url/response_url.")

                deadline = time.monotonic() + self.settings.fal_timeout_seconds
                while time.monotonic() < deadline:
                    if cancel_event and cancel_event.is_set():
                        raise asyncio.CancelledError("Try-on job cancelled by user.")
                    st_resp = await client.get(status_url, headers=headers)
                    if st_resp.status_code >= 400:
                        raise ProviderError(f"Fal.ai status check failed: {st_resp.status_code}")
                    st_data = st_resp.json()
                    status = str(st_data.get("status", "")).upper()
                    if status == "COMPLETED":
                        res_resp = await client.get(response_url, headers=headers)
                        if res_resp.status_code >= 400:
                            raise ProviderError(f"Fal.ai result fetch failed: {res_resp.status_code}")
                        image_url = self._extract_image_url(res_resp.json())
                        break
                    if status in {"FAILED", "CANCELLED"}:
                        raise ProviderError(f"Fal.ai inference failed: {st_data}")
                    await asyncio.sleep(self.settings.fal_poll_interval_seconds)

            if not image_url:
                raise ProviderError("Fal.ai inference timed out or returned no output image URL.")

            img_resp = await client.get(image_url)
            if img_resp.status_code >= 400:
                raise ProviderError(f"Failed to download Fal.ai output image ({img_resp.status_code}).")

            return VtonPassResult(
                image_bytes=img_resp.content,
                provider_name=self.name,
                model_used=model_id,
            )
        finally:
            if own_client:
                await client.aclose()

    @staticmethod
    def _extract_image_url(data: dict) -> Optional[str]:
        images = data.get("images")
        if isinstance(images, list) and images:
            first = images[0]
            if isinstance(first, dict) and first.get("url"):
                return str(first["url"])
            if isinstance(first, str):
                return first
        image = data.get("image")
        if isinstance(image, dict) and image.get("url"):
            return str(image["url"])
        if isinstance(image, str):
            return image
        return None
