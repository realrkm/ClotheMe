"""Application settings loaded from environment variables."""

from functools import lru_cache
from pathlib import Path
from typing import List

from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=".env",
        env_file_encoding="utf-8",
        extra="ignore",
    )

    app_name: str = "ClotheMe AI Backend"
    app_env: str = "development"
    host: str = "0.0.0.0"
    port: int = 8000
    log_level: str = "INFO"

    # Security & privacy
    api_keys: str = ""
    ephemeral_ttl_seconds: int = 1800
    ephemeral_storage_dir: Path = Path("./ephemeral_storage")
    max_upload_mb: int = 15

    # Default VTON provider: fal | gemini | replicate | self_hosted | huggingface
    vton_default_provider: str = "fal"
    vton_force_default_provider: bool = False

    # Google Gemini Native Image Generation (Google AI Studio)
    gemini_api_key: str = ""
    gemini_image_model: str = "gemini-2.5-flash-image"

    # Hugging Face ZeroGPU Space (Free tier IDM-VTON)
    hf_token: str = ""
    hf_space_id: str = "yisol/IDM-VTON"
    hf_denoise_steps: int = 30

    # Fal.ai
    fal_key: str = ""
    fal_fashn_model: str = "fal-ai/fashn/tryon/v1.5"
    fal_catvton_model: str = "fal-ai/cat-vton"
    fal_poll_interval_seconds: float = 2.0
    fal_timeout_seconds: float = 180.0

    # Replicate
    replicate_api_token: str = ""
    replicate_idm_vton_version: str = (
        "c871bb9b046607b680449ecbae55fd8c6d945e0a1948644bf2361b3d021d3ff4"
    )
    replicate_poll_interval_seconds: float = 2.0
    replicate_timeout_seconds: float = 180.0

    # Self-hosted PyTorch GPU worker
    self_hosted_worker_url: str = ""
    self_hosted_worker_token: str = ""
    self_hosted_timeout_seconds: float = 240.0

    # Storage backend
    storage_backend: str = "ephemeral_local"
    s3_bucket: str = ""
    s3_region: str = ""
    s3_endpoint_url: str = ""

    @property
    def accepted_api_keys(self) -> List[str]:
        return [k.strip() for k in self.api_keys.split(",") if k.strip()]

    @property
    def max_upload_bytes(self) -> int:
        return self.max_upload_mb * 1024 * 1024


@lru_cache
def get_settings() -> Settings:
    return Settings()
