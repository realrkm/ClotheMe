"""Asynchronous try-on job manager with real stage tracking, cancellation, and TTL purge."""

from __future__ import annotations

import asyncio
import logging
import uuid
from dataclasses import dataclass, field
from datetime import datetime, timedelta, timezone
from typing import Dict, List, Optional

from app.models.schemas import (
    CaptureMode,
    JobStatus,
    TryOnJobResponse,
    TryOnStageEvent,
)
from app.providers.base import ProviderError, VtonProvider
from app.services.storage import ObjectStorage
from app.services.tryon_pipeline import GarmentInput, TryOnPipelineService

logger = logging.getLogger(__name__)


def _utc_now() -> datetime:
    return datetime.now(timezone.utc)


@dataclass
class _JobRecord:
    job_id: str
    provider_name: str
    capture_mode: CaptureMode
    status: JobStatus
    current_stage_message: str
    created_at: datetime
    updated_at: datetime
    expires_at: datetime
    completed_passes: int = 0
    total_passes: int = 0
    stages: List[TryOnStageEvent] = field(default_factory=list)
    warnings: List[str] = field(default_factory=list)
    result_storage_key: Optional[str] = None
    error_message: Optional[str] = None
    cancel_event: asyncio.Event = field(default_factory=asyncio.Event)
    task: Optional[asyncio.Task] = None

    def to_response(self) -> TryOnJobResponse:
        return TryOnJobResponse(
            job_id=self.job_id,
            status=self.status,
            provider=self.provider_name,
            capture_mode=self.capture_mode,
            current_stage_message=self.current_stage_message,
            completed_passes=self.completed_passes,
            total_passes=self.total_passes,
            stages=list(self.stages),
            warnings=list(self.warnings),
            result_url=(
                f"/api/v1/tryon/jobs/{self.job_id}/result"
                if self.status == JobStatus.COMPLETED and self.result_storage_key
                else None
            ),
            error_message=self.error_message,
            created_at=self.created_at,
            updated_at=self.updated_at,
            expires_at=self.expires_at,
        )


class TryOnJobManager:
    """Manages lifecycle of asynchronous virtual try-on jobs."""

    def __init__(
        self,
        pipeline: TryOnPipelineService,
        storage: ObjectStorage,
        ttl_seconds: int = 1800,
    ) -> None:
        self.pipeline = pipeline
        self.storage = storage
        self.ttl_seconds = ttl_seconds
        self._jobs: Dict[str, _JobRecord] = {}

    def submit_job(
        self,
        person_bytes: bytes,
        garments: List[GarmentInput],
        provider: VtonProvider,
        capture_mode: CaptureMode,
    ) -> TryOnJobResponse:
        now = _utc_now()
        job_id = f"tryon_{uuid.uuid4().hex[:12]}"
        record = _JobRecord(
            job_id=job_id,
            provider_name=provider.name,
            capture_mode=capture_mode,
            status=JobStatus.QUEUED,
            current_stage_message="Queued for virtual try-on processing",
            created_at=now,
            updated_at=now,
            expires_at=now + timedelta(seconds=self.ttl_seconds),
            stages=[
                TryOnStageEvent(
                    stage=JobStatus.QUEUED,
                    message="Queued for virtual try-on processing",
                    timestamp=now,
                )
            ],
        )
        self._jobs[job_id] = record
        record.task = asyncio.create_task(
            self._run_job(record, person_bytes, garments, provider, capture_mode)
        )
        return record.to_response()

    async def _run_job(
        self,
        record: _JobRecord,
        person_bytes: bytes,
        garments: List[GarmentInput],
        provider: VtonProvider,
        capture_mode: CaptureMode,
    ) -> None:
        async def on_stage(
            stage: JobStatus,
            message: str,
            completed: Optional[int],
            total: Optional[int],
        ) -> None:
            now = _utc_now()
            record.status = stage
            record.current_stage_message = message
            record.updated_at = now
            if completed is not None:
                record.completed_passes = completed
            if total is not None:
                record.total_passes = total
            record.stages.append(
                TryOnStageEvent(
                    stage=stage,
                    message=message,
                    timestamp=now,
                    current_step=completed,
                    total_steps=total,
                )
            )

        try:
            output = await self.pipeline.execute(
                person_bytes=person_bytes,
                garments=garments,
                provider=provider,
                capture_mode=capture_mode,
                on_stage=on_stage,
                cancel_event=record.cancel_event,
            )
            key = f"results/{record.job_id}.png"
            self.storage.put_bytes(key, output.final_image_bytes, content_type="image/png")
            now = _utc_now()
            record.result_storage_key = key
            record.completed_passes = output.completed_passes
            record.total_passes = output.total_passes
            record.warnings = output.warnings
            record.status = JobStatus.COMPLETED
            record.current_stage_message = "Virtual try-on complete"
            record.updated_at = now
            record.stages.append(
                TryOnStageEvent(
                    stage=JobStatus.COMPLETED,
                    message="Virtual try-on complete",
                    timestamp=now,
                    current_step=output.completed_passes,
                    total_steps=output.total_passes,
                )
            )
        except asyncio.CancelledError:
            now = _utc_now()
            record.status = JobStatus.CANCELLED
            record.current_stage_message = "Cancelled by user"
            record.updated_at = now
            record.stages.append(
                TryOnStageEvent(
                    stage=JobStatus.CANCELLED,
                    message="Cancelled by user",
                    timestamp=now,
                )
            )
        except (ProviderError, ValueError) as exc:
            logger.warning("Try-on job %s failed: %s", record.job_id, exc)
            now = _utc_now()
            record.status = JobStatus.FAILED
            record.error_message = str(exc)
            record.current_stage_message = "Virtual try-on failed"
            record.updated_at = now
            record.stages.append(
                TryOnStageEvent(
                    stage=JobStatus.FAILED,
                    message=str(exc),
                    timestamp=now,
                )
            )
        except Exception as exc:  # pragma: no cover - defensive catch
            logger.exception("Unexpected failure in try-on job %s", record.job_id)
            now = _utc_now()
            record.status = JobStatus.FAILED
            record.error_message = f"Unexpected processing error: {exc}"
            record.current_stage_message = "Virtual try-on failed"
            record.updated_at = now

    def get_job(self, job_id: str) -> Optional[TryOnJobResponse]:
        rec = self._jobs.get(job_id)
        if not rec:
            return None
        if _utc_now() > rec.expires_at:
            self.delete_job(job_id)
            return None
        return rec.to_response()

    def get_result_bytes(self, job_id: str) -> Optional[bytes]:
        rec = self._jobs.get(job_id)
        if not rec or not rec.result_storage_key:
            return None
        return self.storage.get_bytes(rec.result_storage_key)

    def cancel_or_delete_job(self, job_id: str) -> bool:
        return self.delete_job(job_id)

    def delete_job(self, job_id: str) -> bool:
        rec = self._jobs.get(job_id)
        if not rec:
            return False
        rec.cancel_event.set()
        if rec.task and not rec.task.done():
            rec.task.cancel()
        if rec.result_storage_key:
            self.storage.delete(rec.result_storage_key)
        del self._jobs[job_id]
        return True

    def purge_expired_jobs(self) -> int:
        now = _utc_now()
        expired_ids = [jid for jid, rec in self._jobs.items() if now > rec.expires_at]
        for jid in expired_ids:
            self.delete_job(jid)
        self.storage.purge_expired()
        return len(expired_ids)
