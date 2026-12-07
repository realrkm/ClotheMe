"""FastAPI application entrypoint for ClotheMe AI Backend."""

from __future__ import annotations

import asyncio
import logging
from contextlib import asynccontextmanager
from typing import Optional

from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import JSONResponse

from app.api import routes_garments, routes_health, routes_tryon
from app.config import Settings, get_settings
from app.providers.factory import ProviderRegistry
from app.services.garment_extractor import GarmentExtractorService
from app.services.job_manager import TryOnJobManager
from app.services.storage import EphemeralLocalStorage, ObjectStorage
from app.services.tryon_pipeline import TryOnPipelineService

logger = logging.getLogger(__name__)


def create_app(
    settings: Optional[Settings] = None,
    provider_registry: Optional[ProviderRegistry] = None,
    storage: Optional[ObjectStorage] = None,
) -> FastAPI:
    cfg = settings or get_settings()
    logging.basicConfig(level=getattr(logging, cfg.log_level.upper(), logging.INFO))

    store = storage or EphemeralLocalStorage(
        root_dir=cfg.ephemeral_storage_dir,
        ttl_seconds=cfg.ephemeral_ttl_seconds,
    )
    registry = provider_registry or ProviderRegistry(cfg)
    extractor = GarmentExtractorService(max_upload_bytes=cfg.max_upload_bytes)
    pipeline = TryOnPipelineService(max_upload_bytes=cfg.max_upload_bytes)
    job_manager = TryOnJobManager(
        pipeline=pipeline,
        storage=store,
        ttl_seconds=cfg.ephemeral_ttl_seconds,
    )

    @asynccontextmanager
    async def lifespan(app: FastAPI):
        stop_event = asyncio.Event()

        async def _purge_loop():
            while not stop_event.is_set():
                try:
                    await asyncio.wait_for(stop_event.wait(), timeout=300.0)
                except asyncio.TimeoutError:
                    purged = job_manager.purge_expired_jobs()
                    if purged:
                        logger.info("Purged %d expired try-on jobs/images.", purged)

        purge_task = asyncio.create_task(_purge_loop())
        try:
            yield
        finally:
            stop_event.set()
            purge_task.cancel()

    app = FastAPI(
        title=cfg.app_name,
        version="1.0.0",
        description=(
            "Privacy-first AI backend for ClotheMe Virtual Clothing Try-On. "
            "Provides multi-garment extraction and pluggable sequential virtual try-on inference."
        ),
        lifespan=lifespan,
    )

    app.state.settings = cfg
    app.state.storage = store
    app.state.provider_registry = registry
    app.state.garment_extractor = extractor
    app.state.job_manager = job_manager

    app.add_middleware(
        CORSMiddleware,
        allow_origins=["*"],
        allow_credentials=False,
        allow_methods=["*"],
        allow_headers=["*"],
    )

    @app.middleware("http")
    async def optional_api_key_guard(request: Request, call_next):
        accepted = cfg.accepted_api_keys
        if accepted and request.url.path.startswith("/api/"):
            supplied = request.headers.get("X-API-Key", "").strip()
            if supplied not in accepted:
                return JSONResponse(status_code=401, content={"detail": "Invalid or missing X-API-Key."})
        return await call_next(request)

    app.include_router(routes_health.router)
    app.include_router(routes_garments.router)
    app.include_router(routes_tryon.router)
    return app


app = create_app()
