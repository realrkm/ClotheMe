---
name: clotheme-backend-dev
description: >-
  Run, test, configure, and extend the ClotheMe FastAPI AI backend, including
  pluggable VTON providers (Fal.ai, Replicate, Self-Hosted PyTorch GPU worker),
  garment extraction, and ephemeral privacy storage. Use when modifying backend
  endpoints, adding a new VTON model provider, or debugging AI inference.
---

# ClotheMe Backend Development Skill

## Environment & Test Commands

The backend lives in `backend/` and uses Python 3.12+ with a local virtual environment at `backend/.venv`.

```powershell
# Run full pytest suite
cd d:\Projects\ClotheMe\backend
.\.venv\Scripts\pytest.exe -v

# Start local development server
.\.venv\Scripts\uvicorn.exe app.main:app --host 0.0.0.0 --port 8000 --reload
```

## Provider Configuration (`backend/.env`)

Copy `backend/.env.example` to `backend/.env` and configure at least one VTON provider:
- **Fal.ai (Default)**: Set `FAL_KEY` (`VTON_DEFAULT_PROVIDER=fal`).
- **Replicate**: Set `REPLICATE_API_TOKEN` (`VTON_DEFAULT_PROVIDER=replicate`).
- **Self-Hosted PyTorch GPU Worker**: Deploy `backend/worker/gpu_worker.py` (using `backend/worker/Dockerfile.gpu`) on a CUDA GPU host and set `SELF_HOSTED_WORKER_URL` and optional `SELF_HOSTED_WORKER_TOKEN`.

## Adding a New VTON Provider

1. Create `backend/app/providers/<name>_provider.py` subclassing `VtonProvider` in `backend/app/providers/base.py`.
2. Implement `missing_configuration()` and `async def generate_single_pass(request, cancel_event)`.
3. Never return fake/static images when credentials are missing — raise `ProviderNotConfiguredError` so `/api/v1/tryon/jobs` returns HTTP `503`.
4. Register the provider in `backend/app/providers/factory.py` and add an `httpx.MockTransport` contract test in `backend/tests/test_tryon_pipeline.py`.
5. Run `.\.venv\Scripts\pytest.exe -v` to confirm all tests pass.
