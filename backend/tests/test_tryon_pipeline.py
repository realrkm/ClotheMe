"""Tests for sequential multi-garment layering, async job lifecycle, and provider HTTP contracts."""

import json
import time

import httpx
import pytest
from fastapi.testclient import TestClient

from app.main import create_app
from app.models.schemas import CaptureMode, ClothingCategory, VtonSlot
from app.providers.base import VtonPassRequest
from app.providers.factory import ProviderRegistry
from app.providers.fal_provider import FalVtonProvider
from app.providers.gemini_provider import GeminiVtonProvider
from app.providers.huggingface_provider import HuggingFaceVtonProvider
from app.providers.replicate_provider import ReplicateVtonProvider
from tests.conftest import RecordingTestProvider, make_solid_png


def test_multi_garment_sequential_layering_order_and_job_lifecycle(tmp_settings):
    recorder = RecordingTestProvider()
    tmp_settings.vton_default_provider = "test_provider"
    registry = ProviderRegistry(tmp_settings, providers={"test_provider": recorder})
    app = create_app(settings=tmp_settings, provider_registry=registry)

    with TestClient(app) as client:
        # Intentionally submit outerwear BEFORE shirt and trousers, plus unsupported shoes
        meta = [
            {"category": "jacket", "description": "Tailored charcoal blazer"},
            {"category": "shirt", "description": "Blue striped cotton shirt"},
            {"category": "trousers", "description": "Navy wool trousers"},
            {"category": "shoes", "description": "Brown leather loafers"},
        ]
        submit = client.post(
            "/api/v1/tryon/jobs",
            files=[
                ("person_image", ("person.png", make_solid_png(300, 600), "image/png")),
                ("garment_images", ("jacket.png", make_solid_png(200, 250), "image/png")),
                ("garment_images", ("shirt.png", make_solid_png(200, 250), "image/png")),
                ("garment_images", ("trousers.png", make_solid_png(200, 300), "image/png")),
                ("garment_images", ("shoes.png", make_solid_png(200, 120), "image/png")),
            ],
            data={
                "garment_metadata": json.dumps(meta),
                "capture_mode": "full_body",
            },
        )
        assert submit.status_code == 202
        job_id = submit.json()["job_id"]

        # Poll until completed
        final_job = None
        for _ in range(40):
            poll = client.get(f"/api/v1/tryon/jobs/{job_id}")
            assert poll.status_code == 200
            final_job = poll.json()
            if final_job["status"] in {"completed", "failed"}:
                break
            time.sleep(0.05)

        assert final_job is not None
        assert final_job["status"] == "completed"
        assert final_job["completed_passes"] == 3
        assert final_job["total_passes"] == 3
        assert final_job["result_url"] == f"/api/v1/tryon/jobs/{job_id}/result"
        # Shoes should trigger an honest best-effort warning
        assert any("shoes" in w.lower() for w in final_job["warnings"])

        # Verify strict physical layering order: trousers -> shirt -> jacket
        recorded_categories = [r.category for r in recorder.recorded_requests]
        assert recorded_categories == [
            ClothingCategory.TROUSERS,
            ClothingCategory.SHIRT,
            ClothingCategory.JACKET,
        ]

        # Download generated PNG result
        result_resp = client.get(final_job["result_url"])
        assert result_resp.status_code == 200
        assert result_resp.headers["content-type"] == "image/png"
        assert len(result_resp.content) > 100

        # Delete job and verify privacy cleanup
        del_resp = client.delete(f"/api/v1/tryon/jobs/{job_id}")
        assert del_resp.status_code == 200
        assert client.get(f"/api/v1/tryon/jobs/{job_id}").status_code == 404


@pytest.mark.asyncio
async def test_fal_provider_http_queue_contract(tmp_settings):
    tmp_settings.fal_key = "fal-test-key"
    tmp_settings.fal_poll_interval_seconds = 0.01
    fake_output = make_solid_png(300, 400, (40, 80, 120))

    def handler(request: httpx.Request) -> httpx.Response:
        if request.method == "POST" and "queue.fal.run" in str(request.url):
            assert request.headers["Authorization"] == "Key fal-test-key"
            body = json.loads(request.content)
            assert body["category"] == "tops"
            assert body["restore_background"] is True
            return httpx.Response(
                200,
                json={
                    "status_url": "https://queue.fal.run/status/req-1",
                    "response_url": "https://queue.fal.run/result/req-1",
                },
            )
        if str(request.url) == "https://queue.fal.run/status/req-1":
            return httpx.Response(200, json={"status": "COMPLETED"})
        if str(request.url) == "https://queue.fal.run/result/req-1":
            return httpx.Response(200, json={"images": [{"url": "https://cdn.fal.media/out.png"}]})
        if str(request.url) == "https://cdn.fal.media/out.png":
            return httpx.Response(200, content=fake_output, headers={"Content-Type": "image/png"})
        return httpx.Response(404)

    async with httpx.AsyncClient(transport=httpx.MockTransport(handler)) as client:
        provider = FalVtonProvider(tmp_settings, http_client=client)
        res = await provider.generate_single_pass(
            VtonPassRequest(
                person_image_bytes=make_solid_png(),
                garment_image_bytes=make_solid_png(),
                category=ClothingCategory.SHIRT,
                slot=VtonSlot.UPPER_BODY,
                capture_mode=CaptureMode.UPPER_BODY,
            )
        )
        assert res.image_bytes == fake_output
        assert res.provider_name == "fal"


@pytest.mark.asyncio
async def test_replicate_provider_http_contract(tmp_settings):
    tmp_settings.replicate_api_token = "r8_test_token"
    tmp_settings.replicate_poll_interval_seconds = 0.01
    fake_output = make_solid_png(300, 400, (120, 60, 80))

    def handler(request: httpx.Request) -> httpx.Response:
        if request.method == "POST" and str(request.url) == "https://api.replicate.com/v1/predictions":
            assert request.headers["Authorization"] == "Bearer r8_test_token"
            body = json.loads(request.content)
            assert body["input"]["category"] == "lower_body"
            return httpx.Response(
                201,
                json={
                    "status": "starting",
                    "urls": {"get": "https://api.replicate.com/v1/predictions/pred-1"},
                },
            )
        if str(request.url) == "https://api.replicate.com/v1/predictions/pred-1":
            return httpx.Response(
                200,
                json={"status": "succeeded", "output": "https://replicate.delivery/out.png"},
            )
        if str(request.url) == "https://replicate.delivery/out.png":
            return httpx.Response(200, content=fake_output)
        return httpx.Response(404)

    async with httpx.AsyncClient(transport=httpx.MockTransport(handler)) as client:
        provider = ReplicateVtonProvider(tmp_settings, http_client=client)
        res = await provider.generate_single_pass(
            VtonPassRequest(
                person_image_bytes=make_solid_png(),
                garment_image_bytes=make_solid_png(),
                category=ClothingCategory.JEANS,
                slot=VtonSlot.LOWER_BODY,
                capture_mode=CaptureMode.FULL_BODY,
            )
        )
        assert res.image_bytes == fake_output
        assert res.provider_name == "replicate"


@pytest.mark.asyncio
async def test_huggingface_provider_contract_and_temp_cleanup(tmp_settings):
    fake_output = make_solid_png(300, 400, (80, 140, 110))
    seen = {}

    def fake_predict(person_path, garment_path, description):
        seen["person_exists"] = person_path.exists()
        seen["garment_exists"] = garment_path.exists()
        seen["description"] = description
        seen["tmp_dir"] = person_path.parent
        return fake_output

    provider = HuggingFaceVtonProvider(tmp_settings, predict_fn=fake_predict)
    res = await provider.generate_single_pass(
        VtonPassRequest(
            person_image_bytes=make_solid_png(),
            garment_image_bytes=make_solid_png(),
            category=ClothingCategory.SHIRT,
            slot=VtonSlot.UPPER_BODY,
            capture_mode=CaptureMode.UPPER_BODY,
            garment_description="White linen shirt",
        )
    )
    assert res.image_bytes == fake_output
    assert res.provider_name == "huggingface"
    assert seen["person_exists"] is True
    assert seen["garment_exists"] is True
    assert "White linen shirt" in seen["description"]
    # Verify privacy temp directory was cleaned up immediately
    assert not seen["tmp_dir"].exists()


def test_self_hosted_lan_cpu_worker_end_to_end():
    from worker.gpu_worker import app as worker_app

    with TestClient(worker_app) as client:
        health = client.get("/health")
        assert health.status_code == 200
        assert health.json()["status"] == "ok"

        resp = client.post(
            "/infer",
            files=[
                ("person_image", ("person.png", make_solid_png(400, 600, (220, 215, 210)), "image/png")),
                ("garment_image", ("shirt.png", make_solid_png(220, 260, (30, 60, 120)), "image/png")),
            ],
            data={"slot": "upper_body", "category": "shirt", "capture_mode": "full_body"},
        )
        assert resp.status_code == 200
        assert resp.headers["content-type"] == "image/png"
        assert resp.headers["X-ClotheMe-Model"] == "local-lan-cpu-cv-v1"
        assert "Local LAN CPU" in resp.headers["X-ClotheMe-Warning"]
        assert len(resp.content) > 500


@pytest.mark.asyncio
async def test_gemini_provider_http_contract(tmp_settings):
    import base64

    tmp_settings.gemini_api_key = "AIza-test-key"
    fake_output = make_solid_png(300, 400, (55, 95, 135))

    def handler(request: httpx.Request) -> httpx.Response:
        assert "generativelanguage.googleapis.com" in str(request.url)
        assert "key=AIza-test-key" in str(request.url)
        body = json.loads(request.content)
        assert body["generationConfig"]["responseModalities"] == ["IMAGE"]
        assert len(body["contents"][0]["parts"]) == 3
        return httpx.Response(
            200,
            json={
                "candidates": [
                    {
                        "content": {
                            "parts": [
                                {
                                    "inlineData": {
                                        "mimeType": "image/png",
                                        "data": base64.b64encode(fake_output).decode("ascii"),
                                    }
                                }
                            ]
                        }
                    }
                ]
            },
        )

    async with httpx.AsyncClient(transport=httpx.MockTransport(handler)) as client:
        provider = GeminiVtonProvider(tmp_settings, http_client=client)
        res = await provider.generate_single_pass(
            VtonPassRequest(
                person_image_bytes=make_solid_png(),
                garment_image_bytes=make_solid_png(),
                category=ClothingCategory.JACKET,
                slot=VtonSlot.OUTERWEAR,
                capture_mode=CaptureMode.FULL_BODY,
                garment_description="Charcoal wool blazer",
            )
        )
        assert res.image_bytes == fake_output
        assert res.provider_name == "gemini"
