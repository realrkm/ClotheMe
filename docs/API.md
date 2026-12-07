# ClotheMe Backend API Documentation

Base URL (local development): `http://localhost:8000` (Android Emulator: `http://10.0.2.2:8000`)
Interactive OpenAPI / Swagger UI: `GET /docs`

## Authentication

When `API_KEYS` is configured in `backend/.env`, all `/api/*` endpoints require:
```http
X-API-Key: <your-api-key>
```

---

## 1. Health & Provider Capabilities

### `GET /health`
Returns backend health, privacy TTL settings, and readiness of all VTON providers.

**Response (`200 OK`)**:
```json
{
  "status": "ok",
  "app_name": "ClotheMe AI Backend",
  "environment": "development",
  "default_provider": "fal",
  "ephemeral_ttl_seconds": 1800,
  "providers": [
    {
      "name": "fal",
      "display_name": "Fal.ai (FASHN / CatVTON)",
      "configured": true,
      "is_default": true,
      "supports_multi_pass": true,
      "supported_slots": ["upper_body", "lower_body", "outerwear", "full_body"],
      "missing_configuration": []
    }
  ]
}
```

### `GET /api/v1/providers`
Returns the list of `ProviderStatus` objects for `fal`, `replicate`, and `self_hosted`.

---

## 2. Multi-Garment Extraction

### `POST /api/v1/garments/extract`
Detects one or more clothing items from a photograph (flat-lay, hanger, mannequin, or outfit), removes backgrounds, produces transparent PNG cutouts, classifies each garment into one of 15 categories, and extracts dominant hex colors.

- **Content-Type**: `multipart/form-data`
- **Form fields**:
  - `image` (file, required): JPEG, PNG, or WEBP (max 15 MB)
- **Query params**:
  - `max_items` (int, optional, default `8`, range `1..12`)

**Response (`200 OK`)**:
```json
{
  "extraction_id": "ext_9a8b7c6d5e",
  "extractor_backend": "clotheme_cv_flood_segmentation_v1",
  "item_count": 3,
  "processing_ms": 142,
  "items": [
    {
      "garment_id": "gar_1a2b3c4d5e",
      "suggested_name": "Navy Shirt",
      "category": "shirt",
      "slot": "upper_body",
      "confidence": 0.81,
      "bounding_box": {"x": 0.08, "y": 0.06, "width": 0.35, "height": 0.32},
      "dominant_colors": ["#1C346C"],
      "cutout_png_base64": "<base64-transparent-png>",
      "width": 218,
      "height": 198
    }
  ]
}
```

---

## 3. Asynchronous Virtual Try-On Jobs

### `POST /api/v1/tryon/jobs`
Submits an asynchronous multi-garment virtual try-on job. Garments are automatically ordered by physical layering priority (`lower_body → full_body → upper_body → outerwear`).

- **Content-Type**: `multipart/form-data`
- **Form fields**:
  - `person_image` (file, required)
  - `garment_images` (file[], required, 1+ files)
  - `garment_metadata` (JSON string, required): array matching `garment_images` order, e.g. `[{"category": "shirt", "description": "Blue striped cotton shirt"}]`
  - `capture_mode` (`full_body` | `upper_body`, default `full_body`)
  - `provider` (optional override: `fal` | `replicate` | `self_hosted`)

**Responses**:
- `202 Accepted`: Returns `TryOnJobResponse` with `job_id` and initial `queued` status.
- `503 Service Unavailable`: Returned with `missing_env_vars` if the chosen provider is not configured (never fakes static AI results).

### `GET /api/v1/tryon/jobs/{job_id}`
Polls real backend processing stages (`queued`, `analyzing_photo`, `detecting_pose`, `processing_garments`, `generating_outfit`, `enhancing_image`, `completed`, `failed`, `cancelled`) plus `completed_passes` / `total_passes` and `warnings`.

### `GET /api/v1/tryon/jobs/{job_id}/result`
Downloads the final high-resolution `image/png` once `status == "completed"`.

### `DELETE /api/v1/tryon/jobs/{job_id}`
Cancels an active job and/or immediately purges its generated image from ephemeral storage.
