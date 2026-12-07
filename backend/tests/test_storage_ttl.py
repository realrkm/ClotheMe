"""Tests for privacy-first ephemeral storage TTL and path-traversal protection."""

import os
import time

import pytest

from app.services.storage import EphemeralLocalStorage


def test_ephemeral_storage_put_get_delete_and_ttl(tmp_path):
    store = EphemeralLocalStorage(root_dir=tmp_path / "ephem", ttl_seconds=10)
    store.put_bytes("results/job1.png", b"pngdata")
    assert store.get_bytes("results/job1.png") == b"pngdata"

    # Simulate file older than TTL
    file_path = tmp_path / "ephem" / "results" / "job1.png"
    old_time = time.time() - 30
    os.utime(file_path, (old_time, old_time))

    assert store.purge_expired() == 1
    assert store.get_bytes("results/job1.png") is None


def test_ephemeral_storage_blocks_path_traversal(tmp_path):
    store = EphemeralLocalStorage(root_dir=tmp_path / "ephem", ttl_seconds=60)
    with pytest.raises(ValueError):
        store.put_bytes("../../outside.txt", b"nope")
