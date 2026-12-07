"""Pluggable object storage abstraction with privacy-first ephemeral local TTL storage."""

from __future__ import annotations

import logging
import time
from abc import ABC, abstractmethod
from pathlib import Path
from typing import Optional

logger = logging.getLogger(__name__)


class ObjectStorage(ABC):
    """Abstract storage interface supporting ephemeral local storage and future S3/GCS adapters."""

    @abstractmethod
    def put_bytes(self, key: str, data: bytes, content_type: str = "image/png") -> str:
        """Persist bytes under key and return a storage identifier."""

    @abstractmethod
    def get_bytes(self, key: str) -> Optional[bytes]:
        """Retrieve stored bytes or None if missing/expired."""

    @abstractmethod
    def delete(self, key: str) -> bool:
        """Delete a stored object. Returns True if deleted."""

    @abstractmethod
    def purge_expired(self) -> int:
        """Delete objects older than TTL. Returns count of purged files."""


class EphemeralLocalStorage(ObjectStorage):
    """Privacy-first local filesystem store that automatically purges images after TTL."""

    def __init__(self, root_dir: Path, ttl_seconds: int = 1800) -> None:
        self.root_dir = Path(root_dir).resolve()
        self.ttl_seconds = ttl_seconds
        self.root_dir.mkdir(parents=True, exist_ok=True)

    def _safe_path(self, key: str) -> Path:
        sanitized = key.replace("\\", "/").lstrip("/")
        target = (self.root_dir / sanitized).resolve()
        if not str(target).startswith(str(self.root_dir)):
            raise ValueError(f"Unsafe storage key: {key}")
        return target

    def put_bytes(self, key: str, data: bytes, content_type: str = "image/png") -> str:
        path = self._safe_path(key)
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        return key

    def get_bytes(self, key: str) -> Optional[bytes]:
        path = self._safe_path(key)
        if not path.exists() or not path.is_file():
            return None
        age = time.time() - path.stat().st_mtime
        if age > self.ttl_seconds:
            try:
                path.unlink(missing_ok=True)
            except OSError:
                pass
            return None
        return path.read_bytes()

    def delete(self, key: str) -> bool:
        path = self._safe_path(key)
        if path.exists() and path.is_file():
            path.unlink()
            return True
        return False

    def purge_expired(self) -> int:
        now = time.time()
        purged = 0
        if not self.root_dir.exists():
            return 0
        for file_path in self.root_dir.rglob("*"):
            if file_path.is_file():
                age = now - file_path.stat().st_mtime
                if age > self.ttl_seconds:
                    try:
                        file_path.unlink()
                        purged += 1
                    except OSError as exc:
                        logger.warning("Failed to purge %s: %s", file_path, exc)
        return purged
