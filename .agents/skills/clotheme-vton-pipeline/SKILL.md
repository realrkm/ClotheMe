---
name: clotheme-vton-pipeline
description: >-
  Architectural guide for ClotheMe's sequential multi-garment virtual try-on
  layering pipeline, hybrid online/offline clothing extraction, and privacy-first
  ephemeral image lifecycle. Use when modifying outfit layering, garment slots,
  status polling, or privacy controls.
---

# ClotheMe VTON Pipeline & Privacy Skill

## Physical Layering Order

Both Android (`VtonSlot.layerOrder` in `core/model`) and FastAPI (`SLOT_LAYER_PRIORITY` in `backend/app/services/tryon_pipeline.py`) enforce strict physical layering:
1. `lower_body` (trousers, jeans, shorts, skirt)
2. `full_body` (dress, suit)
3. `upper_body` (t-shirt, shirt, blouse, sweater, hoodie)
4. `outerwear` (jacket, coat — always applied *over* inner tops)
5. `footwear` & `accessory` (best-effort; unsupported providers emit explicit warnings rather than silently failing)

## Stage Reporting Contract (No Fabricated Progress)

`ProcessingScreen.kt` renders real backend `TryOnJobStatus` states (`analyzing_photo` → `detecting_pose` → `processing_garments` → `generating_outfit` with real `completed_passes / total_passes` → `enhancing_image` → `completed`). Never introduce fake percentage timers.

## Privacy & Ephemeral Data Lifecycle

- Android stores all personal photos and wardrobe cutouts in app-private `filesDir` (`wardrobe/`, `captures/`, `results/`).
- After downloading a completed result PNG, `ClotheMeRepository.runVirtualTryOn` immediately calls `DELETE /api/v1/tryon/jobs/{jobId}` to purge backend ephemeral storage.
- Any un-deleted backend files are automatically swept after `EPHEMERAL_TTL_SECONDS` by `EphemeralLocalStorage.purge_expired()`.
