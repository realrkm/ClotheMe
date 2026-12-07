"""Provider registry and factory."""

from __future__ import annotations

from typing import Dict, List, Optional

from app.config import Settings
from app.models.schemas import ProviderStatus
from app.providers.base import ProviderError, VtonProvider
from app.providers.fal_provider import FalVtonProvider
from app.providers.gemini_provider import GeminiVtonProvider
from app.providers.huggingface_provider import HuggingFaceVtonProvider
from app.providers.replicate_provider import ReplicateVtonProvider
from app.providers.self_hosted_provider import SelfHostedVtonProvider


class ProviderRegistry:
    """Maintains all configured and available VTON inference providers."""

    def __init__(self, settings: Settings, providers: Optional[Dict[str, VtonProvider]] = None) -> None:
        self.settings = settings
        self._providers: Dict[str, VtonProvider] = providers or {
            "fal": FalVtonProvider(settings),
            "gemini": GeminiVtonProvider(settings),
            "replicate": ReplicateVtonProvider(settings),
            "self_hosted": SelfHostedVtonProvider(settings),
            "huggingface": HuggingFaceVtonProvider(settings),
        }

    def get(self, provider_name: Optional[str] = None) -> VtonProvider:
        target = (provider_name or self.settings.vton_default_provider).strip().lower()
        if target not in self._providers:
            available = ", ".join(sorted(self._providers.keys()))
            raise ProviderError(f"Unknown VTON provider '{target}'. Available: {available}")
        return self._providers[target]

    def list_statuses(self) -> List[ProviderStatus]:
        default_name = self.settings.vton_default_provider.strip().lower()
        return [
            provider.status(is_default=(name == default_name))
            for name, provider in self._providers.items()
        ]
