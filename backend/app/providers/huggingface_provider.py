"""Hugging Face ZeroGPU Space Virtual Try-On provider adapter (yisol/IDM-VTON)."""

from __future__ import annotations

import asyncio
import importlib.util
import tempfile
from pathlib import Path
from typing import Callable, List, Optional

from app.config import Settings
from app.models.schemas import VtonSlot
from app.providers.base import (
    ProviderError,
    ProviderNotConfiguredError,
    VtonPassRequest,
    VtonPassResult,
    VtonProvider,
)


class HuggingFaceVtonProvider(VtonProvider):
    """Free-tier cloud GPU virtual try-on via Hugging Face Spaces (ZeroGPU)."""

    name = "huggingface"
    display_name = "Hugging Face ZeroGPU (IDM-VTON)"
    supported_slots = [
        VtonSlot.UPPER_BODY,
        VtonSlot.LOWER_BODY,
        VtonSlot.OUTERWEAR,
        VtonSlot.FULL_BODY,
    ]
    notes = (
        "Runs IDM-VTON on Hugging Face Spaces ZeroGPU (free tier). "
        "Works out of the box; set optional HF_TOKEN in backend/.env for higher daily quota."
    )

    def __init__(
        self,
        settings: Settings,
        predict_fn: Optional[Callable[[Path, Path, str], bytes]] = None,
    ) -> None:
        self.settings = settings
        self._custom_predict_fn = predict_fn

    def missing_configuration(self) -> List[str]:
        missing: List[str] = []
        if not self.settings.hf_space_id.strip():
            missing.append("HF_SPACE_ID")
        if self._custom_predict_fn is None and importlib.util.find_spec("gradio_client") is None:
            missing.append("gradio_client (pip install gradio_client)")
        return missing

    async def generate_single_pass(
        self,
        request: VtonPassRequest,
        cancel_event: Optional[asyncio.Event] = None,
    ) -> VtonPassResult:
        if not self.is_configured:
            raise ProviderNotConfiguredError(self.name, self.missing_configuration())
        if cancel_event and cancel_event.is_set():
            raise asyncio.CancelledError("Try-on job cancelled by user.")

        description = request.garment_description.strip() or request.category.value.replace("_", " ")
        # Enrich description with garment slot so IDM-VTON targets the right region accurately
        slot_hint = request.slot.value.replace("_", " ")
        full_description = f"{description} ({slot_hint})"

        def _run_sync() -> bytes:
            with tempfile.TemporaryDirectory(prefix="clotheme_hf_") as tmp_dir:
                tmp = Path(tmp_dir)
                person_path = tmp / "person.png"
                garment_path = tmp / "garment.png"
                person_path.write_bytes(request.person_image_bytes)
                garment_path.write_bytes(request.garment_image_bytes)

                if self._custom_predict_fn is not None:
                    return self._custom_predict_fn(person_path, garment_path, full_description)

                from gradio_client import Client, handle_file

                token = self.settings.hf_token.strip() or None
                client = Client(self.settings.hf_space_id.strip(), token=token)
                result = client.predict(
                    dict={
                        "background": handle_file(str(person_path)),
                        "layers": [],
                        "composite": None,
                    },
                    garm_img=handle_file(str(garment_path)),
                    garment_des=full_description,
                    is_checked=True,
                    is_checked_crop=False,
                    denoise_steps=self.settings.hf_denoise_steps,
                    seed=42,
                    api_name="/tryon",
                )

                # yisol/IDM-VTON returns (output_image_path, masked_image_path)
                output_path = result[0] if isinstance(result, (tuple, list)) else result
                if isinstance(output_path, dict):
                    output_path = output_path.get("path") or output_path.get("url")
                if not output_path or not Path(str(output_path)).exists():
                    raise ProviderError(
                        f"Hugging Face Space '{self.settings.hf_space_id}' returned no output image."
                    )
                return Path(str(output_path)).read_bytes()

        try:
            image_bytes = await asyncio.to_thread(_run_sync)
        except asyncio.CancelledError:
            raise
        except ProviderError:
            raise
        except Exception as exc:
            raise ProviderError(
                f"Hugging Face ZeroGPU inference failed ({self.settings.hf_space_id}): {exc}"
            ) from exc

        return VtonPassResult(
            image_bytes=image_bytes,
            provider_name=self.name,
            model_used=self.settings.hf_space_id.strip(),
        )
