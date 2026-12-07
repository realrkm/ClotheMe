"""Self-hosted PyTorch/Diffusers GPU Worker provider adapter (CatVTON / IDM-VTON)."""

from __future__ import annotations

import asyncio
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


class SelfHostedVtonProvider(VtonProvider):
    name = "self_hosted"
    display_name = "Self-Hosted GPU Worker (PyTorch CatVTON / IDM-VTON)"
    supported_slots = [
        VtonSlot.UPPER_BODY,
        VtonSlot.LOWER_BODY,
        VtonSlot.OUTERWEAR,
        VtonSlot.FULL_BODY,
    ]
    notes = (
        "Connects to ClotheMe's standalone PyTorch GPU worker (worker/gpu_worker.py) "
        "deployed on RunPod, Modal, or a dedicated CUDA VM."
    )

    def __init__(
        self,
        settings: Settings,
        http_client: Optional[httpx.AsyncClient] = None,
    ) -> None:
        self.settings = settings
        self._external_client = http_client

    def missing_configuration(self) -> List[str]:
        return [] if self.settings.self_hosted_worker_url.strip() else ["SELF_HOSTED_WORKER_URL"]

    async def generate_single_pass(
        self,
        request: VtonPassRequest,
        cancel_event: Optional[asyncio.Event] = None,
    ) -> VtonPassResult:
        if not self.is_configured:
            raise ProviderNotConfiguredError(self.name, self.missing_configuration())
        if cancel_event and cancel_event.is_set():
            raise asyncio.CancelledError("Try-on job cancelled by user.")

        endpoint = self.settings.self_hosted_worker_url.rstrip("/") + "/infer"
        headers = {}
        if self.settings.self_hosted_worker_token.strip():
            headers["Authorization"] = f"Bearer {self.settings.self_hosted_worker_token.strip()}"

        files = {
            "person_image": ("person.png", request.person_image_bytes, "image/png"),
            "garment_image": ("garment.png", request.garment_image_bytes, "image/png"),
        }
        data = {
            "slot": request.slot.value,
            "category": request.category.value,
            "description": request.garment_description,
            "capture_mode": request.capture_mode.value,
        }

        own_client = self._external_client is None
        client = self._external_client or httpx.AsyncClient(
            timeout=self.settings.self_hosted_timeout_seconds,
            trust_env=False,
        )
        try:
            resp = await client.post(endpoint, files=files, data=data, headers=headers)
            if resp.status_code >= 400:
                raise ProviderError(
                    f"Self-hosted GPU worker error ({resp.status_code}): {resp.text[:300]}"
                )
            warnings = []
            worker_warning = resp.headers.get("X-ClotheMe-Warning")
            if worker_warning:
                warnings.append(worker_warning)
            return VtonPassResult(
                image_bytes=resp.content,
                provider_name=self.name,
                model_used=resp.headers.get("X-ClotheMe-Model", "self-hosted-catvton"),
                warnings=warnings,
            )
        finally:
            if own_client:
                await client.aclose()
