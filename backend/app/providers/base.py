"""Abstract interface and domain types for pluggable Virtual Try-On providers."""

from __future__ import annotations

from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from typing import List, Optional

from app.models.schemas import CaptureMode, ClothingCategory, ProviderStatus, VtonSlot


class ProviderError(RuntimeError):
    """Base error raised by a VTON provider."""


class ProviderNotConfiguredError(ProviderError):
    """Raised when a VTON provider is invoked without required credentials or endpoint."""

    def __init__(self, provider_name: str, missing: List[str]) -> None:
        self.provider_name = provider_name
        self.missing = missing
        super().__init__(
            f"VTON provider '{provider_name}' is not configured. "
            f"Set the following environment variables: {', '.join(missing)}"
        )


@dataclass
class VtonPassRequest:
    person_image_bytes: bytes
    garment_image_bytes: bytes
    category: ClothingCategory
    slot: VtonSlot
    capture_mode: CaptureMode = CaptureMode.FULL_BODY
    garment_description: str = ""
    preserve_identity: bool = True


@dataclass
class VtonPassResult:
    image_bytes: bytes
    provider_name: str
    model_used: str
    warnings: List[str] = field(default_factory=list)


class VtonProvider(ABC):
    """Pluggable provider contract for single-pass virtual garment transfer."""

    name: str
    display_name: str
    supported_slots: List[VtonSlot]
    notes: str = ""

    @abstractmethod
    def missing_configuration(self) -> List[str]:
        """Return list of missing environment variable names."""

    @property
    def is_configured(self) -> bool:
        return len(self.missing_configuration()) == 0

    def status(self, is_default: bool = False) -> ProviderStatus:
        return ProviderStatus(
            name=self.name,
            display_name=self.display_name,
            configured=self.is_configured,
            is_default=is_default,
            supports_multi_pass=True,
            supported_slots=self.supported_slots,
            missing_configuration=self.missing_configuration(),
            notes=self.notes,
        )

    @abstractmethod
    async def generate_single_pass(
        self,
        request: VtonPassRequest,
        cancel_event: Optional[object] = None,
    ) -> VtonPassResult:
        """Run one virtual try-on pass and return the generated PNG/JPEG bytes."""
