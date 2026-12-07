"""Health and provider capability inspection endpoints."""

from typing import List

from fastapi import APIRouter, Request

from app.models.schemas import HealthResponse, ProviderStatus

router = APIRouter(tags=["Health & Providers"])


@router.get("/health", response_model=HealthResponse)
async def health_check(request: Request) -> HealthResponse:
    settings = request.app.state.settings
    registry = request.app.state.provider_registry
    return HealthResponse(
        status="ok",
        app_name=settings.app_name,
        environment=settings.app_env,
        default_provider=settings.vton_default_provider,
        ephemeral_ttl_seconds=settings.ephemeral_ttl_seconds,
        providers=registry.list_statuses(),
    )


@router.get("/api/v1/providers", response_model=List[ProviderStatus])
async def list_providers(request: Request) -> List[ProviderStatus]:
    return request.app.state.provider_registry.list_statuses()
