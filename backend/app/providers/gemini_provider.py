"""Google Gemini Native Image Generation VTON provider adapter (gemini-2.5-flash-image)."""

from __future__ import annotations

import asyncio
import base64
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


class GeminiVtonProvider(VtonProvider):
    """Photorealistic virtual try-on powered by Google Gemini native image editing."""

    name = "gemini"
    display_name = "Google Gemini (gemini-2.5-flash-image)"
    supported_slots = [
        VtonSlot.UPPER_BODY,
        VtonSlot.LOWER_BODY,
        VtonSlot.OUTERWEAR,
        VtonSlot.FULL_BODY,
        VtonSlot.FOOTWEAR,
        VtonSlot.ACCESSORY,
    ]
    notes = (
        "Photorealistic identity-preserving virtual try-on via Google AI Studio "
        "(gemini-2.5-flash-image). Supports all garment slots including footwear & accessories."
    )

    def __init__(
        self,
        settings: Settings,
        http_client: Optional[httpx.AsyncClient] = None,
    ) -> None:
        self.settings = settings
        self._external_client = http_client

    def missing_configuration(self) -> List[str]:
        return [] if self.settings.gemini_api_key.strip() else ["GEMINI_API_KEY"]

    async def generate_single_pass(
        self,
        request: VtonPassRequest,
        cancel_event: Optional[asyncio.Event] = None,
    ) -> VtonPassResult:
        if not self.is_configured:
            raise ProviderNotConfiguredError(self.name, self.missing_configuration())
        if cancel_event and cancel_event.is_set():
            raise asyncio.CancelledError("Try-on job cancelled by user.")

        model = self.settings.gemini_image_model.strip() or "gemini-2.5-flash-image"
        url = (
            f"https://generativelanguage.googleapis.com/v1beta/models/"
            f"{model}:generateContent?key={self.settings.gemini_api_key.strip()}"
        )

        garment_desc = request.garment_description.strip() or request.category.value.replace("_", " ")
        slot_desc = request.slot.value.replace("_", " ")
        layer_instruction = (
            "Layer this outerwear cleanly OVER the person's existing inner shirt/top without removing the inner layer."
            if request.slot == VtonSlot.OUTERWEAR
            else f"Replace only the person's {slot_desc} clothing with this exact garment."
        )

        prompt = (
            f"Virtual clothing try-on task. Image 1 is the real person. Image 2 is the target garment "
            f"({garment_desc}, category: {request.category.value.replace('_', ' ')}). "
            f"{layer_instruction} "
            f"Preserve the person's EXACT face, facial features, skin tone, hair, pose, body proportions, "
            f"hands, and original background. Accurately retain the garment's exact color, pattern, print, "
            f"fabric texture, buttons, collar, sleeves, and length with realistic natural folds, drape, "
            f"and shadows matching the original lighting. Output only the single photorealistic edited photograph."
        )

        payload = {
            "contents": [
                {
                    "parts": [
                        {"text": prompt},
                        {
                            "inline_data": {
                                "mime_type": "image/png",
                                "data": base64.b64encode(request.person_image_bytes).decode("ascii"),
                            }
                        },
                        {
                            "inline_data": {
                                "mime_type": "image/png",
                                "data": base64.b64encode(request.garment_image_bytes).decode("ascii"),
                            }
                        },
                    ]
                }
            ],
            "generationConfig": {
                "responseModalities": ["IMAGE"],
            },
        }

        own_client = self._external_client is None
        client = self._external_client or httpx.AsyncClient(timeout=120.0)
        try:
            resp = await client.post(url, json=payload)
            if resp.status_code >= 400:
                raise ProviderError(
                    f"Gemini API error ({resp.status_code}): {resp.text[:300]}"
                )
            data = resp.json()
            image_b64 = self._extract_image_base64(data)
            if not image_b64:
                raise ProviderError("Gemini API response did not contain an output image.")
            return VtonPassResult(
                image_bytes=base64.b64decode(image_b64),
                provider_name=self.name,
                model_used=model,
            )
        finally:
            if own_client:
                await client.aclose()

    @staticmethod
    def _extract_image_base64(data: dict) -> Optional[str]:
        candidates = data.get("candidates") or []
        for cand in candidates:
            parts = cand.get("content", {}).get("parts") or []
            for part in parts:
                inline = part.get("inlineData") or part.get("inline_data")
                if isinstance(inline, dict) and inline.get("data"):
                    return str(inline["data"])
        return None
