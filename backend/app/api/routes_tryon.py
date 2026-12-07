"""Virtual Try-On async job submission, status polling, result streaming, and deletion."""

from __future__ import annotations

import json
from typing import List, Optional

from fastapi import APIRouter, File, Form, HTTPException, Request, Response, UploadFile

from app.models.schemas import (
    CaptureMode,
    ClothingCategory,
    GarmentLayerSpec,
    TryOnJobResponse,
)
from app.providers.base import ProviderError, ProviderNotConfiguredError
from app.services.tryon_pipeline import GarmentInput

router = APIRouter(prefix="/api/v1/tryon", tags=["Virtual Try-On"])


@router.post("/jobs", response_model=TryOnJobResponse, status_code=202)
async def create_tryon_job(
    request: Request,
    person_image: UploadFile = File(..., description="Captured person photograph"),
    garment_images: List[UploadFile] = File(..., description="One or more garment images"),
    garment_metadata: str = Form(
        ...,
        description='JSON array of objects matching garment_images order: [{"category": "shirt", "description": "Blue striped shirt"}]',
    ),
    capture_mode: CaptureMode = Form(default=CaptureMode.FULL_BODY),
    provider: Optional[str] = Form(default=None, description="Optional override: fal | replicate | self_hosted"),
) -> TryOnJobResponse:
    registry = request.app.state.provider_registry
    job_manager = request.app.state.job_manager
    settings = request.app.state.settings

    effective_provider = None if settings.vton_force_default_provider else provider
    try:
        selected_provider = registry.get(effective_provider)
    except ProviderError as exc:
        raise HTTPException(status_code=400, detail=str(exc)) from exc

    if not selected_provider.is_configured:
        missing = selected_provider.missing_configuration()
        raise HTTPException(
            status_code=503,
            detail={
                "error": "provider_not_configured",
                "provider": selected_provider.name,
                "missing_env_vars": missing,
                "message": (
                    f"VTON provider '{selected_provider.display_name}' is not configured on the backend. "
                    f"Please configure {', '.join(missing)} in backend/.env."
                ),
            },
        )

    try:
        parsed_meta = json.loads(garment_metadata)
        if not isinstance(parsed_meta, list):
            raise ValueError("garment_metadata must be a JSON array.")
        specs = [GarmentLayerSpec.model_validate(item) for item in parsed_meta]
    except Exception as exc:
        raise HTTPException(status_code=400, detail=f"Invalid garment_metadata JSON: {exc}") from exc

    if len(specs) != len(garment_images) or not garment_images:
        raise HTTPException(
            status_code=400,
            detail="garment_metadata length must match garment_images count and be at least 1.",
        )

    person_bytes = await person_image.read()
    garment_inputs: List[GarmentInput] = []
    for file, spec in zip(garment_images, specs):
        g_bytes = await file.read()
        garment_inputs.append(
            GarmentInput(
                image_bytes=g_bytes,
                category=ClothingCategory(spec.category),
                description=spec.description,
            )
        )

    return job_manager.submit_job(
        person_bytes=person_bytes,
        garments=garment_inputs,
        provider=selected_provider,
        capture_mode=capture_mode,
    )


@router.get("/jobs/{job_id}", response_model=TryOnJobResponse)
async def get_tryon_job(request: Request, job_id: str) -> TryOnJobResponse:
    job = request.app.state.job_manager.get_job(job_id)
    if not job:
        raise HTTPException(status_code=404, detail=f"Try-on job '{job_id}' not found or expired.")
    return job


@router.get("/jobs/{job_id}/result")
async def get_tryon_result(request: Request, job_id: str) -> Response:
    job = request.app.state.job_manager.get_job(job_id)
    if not job:
        raise HTTPException(status_code=404, detail=f"Try-on job '{job_id}' not found or expired.")
    data = request.app.state.job_manager.get_result_bytes(job_id)
    if not data:
        raise HTTPException(
            status_code=409,
            detail=f"Result for job '{job_id}' is not ready (status: {job.status.value}).",
        )
    return Response(content=data, media_type="image/png")


@router.delete("/jobs/{job_id}")
async def delete_tryon_job(request: Request, job_id: str) -> dict:
    deleted = request.app.state.job_manager.cancel_or_delete_job(job_id)
    if not deleted:
        raise HTTPException(status_code=404, detail=f"Try-on job '{job_id}' not found.")
    return {"job_id": job_id, "deleted": True}
