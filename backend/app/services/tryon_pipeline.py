"""Sequential layered multi-garment Virtual Try-On pipeline."""

from __future__ import annotations

import asyncio
from dataclasses import dataclass
from typing import Awaitable, Callable, List, Optional

from app.models.schemas import (
    CATEGORY_TO_SLOT,
    CaptureMode,
    ClothingCategory,
    JobStatus,
    VtonSlot,
)
from app.providers.base import VtonPassRequest, VtonProvider
from app.services.image_utils import (
    enhance_tryon_output,
    load_image_from_bytes,
    resize_max_side,
    to_png_bytes,
)

# Physical garment layering order: inner/base layers first, outerwear last.
SLOT_LAYER_PRIORITY = {
    VtonSlot.LOWER_BODY: 1,
    VtonSlot.FULL_BODY: 2,
    VtonSlot.UPPER_BODY: 3,
    VtonSlot.OUTERWEAR: 4,
    VtonSlot.FOOTWEAR: 5,
    VtonSlot.ACCESSORY: 6,
}


@dataclass
class GarmentInput:
    image_bytes: bytes
    category: ClothingCategory
    description: str = ""

    @property
    def slot(self) -> VtonSlot:
        return CATEGORY_TO_SLOT[self.category]


@dataclass
class TryOnPipelineOutput:
    final_image_bytes: bytes
    completed_passes: int
    total_passes: int
    warnings: List[str]


StageCallback = Callable[[JobStatus, str, Optional[int], Optional[int]], Awaitable[None]]


def order_garments_for_layering(garments: List[GarmentInput]) -> List[GarmentInput]:
    """Sort garments so bottoms & inner tops are applied before outerwear."""
    return sorted(garments, key=lambda g: SLOT_LAYER_PRIORITY[g.slot])


class TryOnPipelineService:
    """Executes multi-garment virtual try-on sequentially while respecting layering."""

    def __init__(self, max_upload_bytes: int = 15 * 1024 * 1024) -> None:
        self.max_upload_bytes = max_upload_bytes

    async def execute(
        self,
        person_bytes: bytes,
        garments: List[GarmentInput],
        provider: VtonProvider,
        capture_mode: CaptureMode,
        on_stage: StageCallback,
        cancel_event: Optional[asyncio.Event] = None,
    ) -> TryOnPipelineOutput:
        if not garments:
            raise ValueError("At least one garment is required for virtual try-on.")

        def _check_cancel() -> None:
            if cancel_event and cancel_event.is_set():
                raise asyncio.CancelledError("Try-on job cancelled by user.")

        _check_cancel()
        await on_stage(JobStatus.ANALYZING_PHOTO, "Validating and normalizing person photograph", None, None)
        person_img = resize_max_side(
            load_image_from_bytes(person_bytes, max_bytes=self.max_upload_bytes).convert("RGB"),
            max_side=1024,
        )
        current_person_bytes = to_png_bytes(person_img)

        _check_cancel()
        await on_stage(
            JobStatus.DETECTING_POSE,
            f"Preparing {capture_mode.value.replace('_', ' ')} alignment and garment layers",
            None,
            None,
        )

        ordered = order_garments_for_layering(garments)
        executable: List[GarmentInput] = []
        warnings: List[str] = []

        for g in ordered:
            if g.slot in provider.supported_slots:
                executable.append(g)
            else:
                warnings.append(
                    f"Best-effort notice: '{g.category.value.replace('_', ' ')}' ({g.slot.value}) "
                    f"is not natively transformed by {provider.display_name}; original region preserved."
                )

        if not executable:
            raise ValueError(
                f"None of the selected garments are supported by provider '{provider.display_name}'."
            )

        _check_cancel()
        await on_stage(
            JobStatus.PROCESSING_GARMENTS,
            f"Normalizing {len(executable)} garment layer(s) for transfer",
            0,
            len(executable),
        )

        normalized_garments: List[tuple[GarmentInput, bytes]] = []
        for g in executable:
            g_img = resize_max_side(
                load_image_from_bytes(g.image_bytes, max_bytes=self.max_upload_bytes).convert("RGBA"),
                max_side=1024,
            )
            normalized_garments.append((g, to_png_bytes(g_img)))

        total_passes = len(normalized_garments)
        completed_passes = 0

        for idx, (garment, garment_png) in enumerate(normalized_garments, start=1):
            _check_cancel()
            label = garment.category.value.replace("_", " ")
            await on_stage(
                JobStatus.GENERATING_OUTFIT,
                f"Fitting {label} (layer {idx} of {total_passes}) via {provider.display_name}",
                idx - 1,
                total_passes,
            )
            pass_result = await provider.generate_single_pass(
                VtonPassRequest(
                    person_image_bytes=current_person_bytes,
                    garment_image_bytes=garment_png,
                    category=garment.category,
                    slot=garment.slot,
                    capture_mode=capture_mode,
                    garment_description=garment.description or label,
                    preserve_identity=True,
                ),
                cancel_event=cancel_event,
            )
            current_person_bytes = pass_result.image_bytes
            warnings.extend(pass_result.warnings)
            completed_passes = idx

        _check_cancel()
        await on_stage(
            JobStatus.ENHANCING_IMAGE,
            "Applying final identity-preserving polish",
            completed_passes,
            total_passes,
        )
        final_bytes = enhance_tryon_output(current_person_bytes)

        return TryOnPipelineOutput(
            final_image_bytes=final_bytes,
            completed_passes=completed_passes,
            total_passes=total_passes,
            warnings=warnings,
        )
