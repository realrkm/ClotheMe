"""Tests for health, provider reporting, auth guard, and unconfigured 503 behavior."""

import json

from fastapi.testclient import TestClient

from app.main import create_app
from tests.conftest import make_solid_png


def test_health_and_providers_report_missing_env_vars(tmp_settings):
    app = create_app(settings=tmp_settings)
    with TestClient(app) as client:
        resp = client.get("/health")
        assert resp.status_code == 200
        body = resp.json()
        assert body["status"] == "ok"
        assert body["default_provider"] == "fal"
        providers = {p["name"]: p for p in body["providers"]}
        assert set(providers.keys()) == {"fal", "gemini", "replicate", "self_hosted", "huggingface"}
        assert providers["fal"]["configured"] is False
        assert "FAL_KEY" in providers["fal"]["missing_configuration"]
        assert providers["gemini"]["configured"] is False
        assert "GEMINI_API_KEY" in providers["gemini"]["missing_configuration"]
        assert providers["replicate"]["configured"] is False
        assert "REPLICATE_API_TOKEN" in providers["replicate"]["missing_configuration"]
        assert providers["huggingface"]["configured"] is True


def test_unconfigured_provider_returns_503_instead_of_faking_ai(tmp_settings):
    app = create_app(settings=tmp_settings)
    with TestClient(app) as client:
        resp = client.post(
            "/api/v1/tryon/jobs",
            files=[
                ("person_image", ("person.png", make_solid_png(), "image/png")),
                ("garment_images", ("shirt.png", make_solid_png(), "image/png")),
            ],
            data={
                "garment_metadata": json.dumps([{"category": "shirt", "description": "Blue shirt"}]),
                "capture_mode": "full_body",
            },
        )
        assert resp.status_code == 503
        detail = resp.json()["detail"]
        assert detail["error"] == "provider_not_configured"
        assert "FAL_KEY" in detail["missing_env_vars"]


def test_optional_api_key_guard_enforces_header(tmp_settings):
    tmp_settings.api_keys = "secret-test-key"
    app = create_app(settings=tmp_settings)
    with TestClient(app) as client:
        # Health stays accessible
        assert client.get("/health").status_code == 200
        # API routes require X-API-Key
        assert client.get("/api/v1/providers").status_code == 401
        assert (
            client.get("/api/v1/providers", headers={"X-API-Key": "secret-test-key"}).status_code
            == 200
        )
