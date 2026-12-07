"""Replicate Virtual Try-On provider adapter (IDM-VTON)."""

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

_SLOT_TO_IDM_CATEGORY = {
    VtonSlot.UPPER_BODY: "upper_body",
    VtonSlot.OUTERWEAR: "upper_body",
    VtonSlot.LOWER_BODY: "lower_body",
    VtonSlot.FULL_BODY: "dresses",
}


class ReplicateVtonProvider(VtonProvider):
    name = "replicate"
    display_name = "Replicate (IDM-VTON)"
    supported_slots = [
        VtonSlot.UPPER_BODY,
        VtonSlot.LOWER_BODY,
        VtonSlot.OUTERWEAR,
        VtonSlot.FULL_BODY,
    ]
    notes = "Hosted IDM-VTON inference via Replicate Predictions API."

    def __init__(
        self,
        settings: Settings,
        http_client: Optional[httpx.AsyncClient] = None,
    ) -> None:
        self.settings = settings
        self._external_client = http_client

    def missing_configuration(self) -> List[str]:
        return [] if self.settings.replicate_api_token.strip() else ["REPLICATE_API_TOKEN"]

    async def generate_single_pass(
        self,
        request: VtonPassRequest,
        cancel_event: Optional[asyncio.Event] = None,
    ) -> VtonPassResult:
        if not self.is_configured:
            raise ProviderNotConfiguredError(self.name, self.missing_configuration())

        idm_category = _SLOT_TO_IDM_CATEGORY.get(request.slot)
        if idm_category is None:
            raise ProviderError(f"Replicate IDM-VTON does not support slot '{request.slot.value}'.")

        headers = {
            "Authorization": f"Bearer {self.settings.replicate_api_token.strip()}",
            "Content-Type": "application/json",
        }
        payload = {
            "version": self.settings.replicate_idm_vton_version,
            "input": {
                "human_img": to_data_uri(request.person_image_bytes, "image/png"),
                "garm_img": to_data_uri(request.garment_image_bytes, "image/png"),
                "garment_des": request.garment_description or request.category.value.replace("_", " "),
                "category": idm_category,
                "crop": False,
                "steps": 30,
            },
        }

        own_client = self._external_client is None
        client = self._external_client or httpx.AsyncClient(timeout=60.0)
        try:
            create_resp = await client.post(
                "https://api.replicate.com/v1/predictions",
                json=payload,
                headers=headers,
            )
            if create_resp.status_code >= 400:
                raise ProviderError(
                    f"Replicate submit failed ({create_resp.status_code}): {create_resp.text[:300]}"
                )
            pred = create_resp.json()
            poll_url = pred.get("urls", {}).get("get")
            output_url = self._extract_output_url(pred)

            deadline = time.monotonic() + self.settings.replicate_timeout_seconds
            while not output_url and time.monotonic() < deadline:
                if cancel_event and cancel_event.is_set():
                    raise asyncio.CancelledError("Try-on job cancelled by user.")
                if not poll_url:
                    raise ProviderError("Replicate response missing polling URL.")
                await asyncio.sleep(self.settings.replicate_poll_interval_seconds)
                st_resp = await client.get(poll_url, headers=headers)
                if st_resp.status_code >= 400:
                    raise ProviderError(f"Replicate poll failed: {st_resp.status_code}")
                pred = st_resp.json()
                status = pred.get("status")
                if status == "succeeded":
                    output_url = self._extract_output_url(pred)
                    break
                if status in {"failed", "canceled"}:
                    raise ProviderError(f"Replicate inference failed: {pred.get('error')}")

            if not output_url:
                raise ProviderError("Replicate inference timed out or returned no image.")

            img_resp = await client.get(output_url)
            if img_resp.status_code >= 400:
                raise ProviderError(f"Failed to download Replicate output ({img_resp.status_code}).")

            return VtonPassResult(
                image_bytes=img_resp.content,
                provider_name=self.name,
                model_used=f"idm-vton:{self.settings.replicate_idm_vton_version[:12]}",
            )
        finally:
            if own_client:
                await client.aclose()

    @staticmethod
    def _extract_output_url(pred: dict) -> Optional[str]:
        output = pred.get("output")
        if isinstance(output, str) and output.startswith("http"):
            return output
        if isinstance(output, list) and output and isinstance(output[0], str):
            return output[0]
        return None
