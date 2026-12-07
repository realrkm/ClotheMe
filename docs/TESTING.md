# ClotheMe Testing Documentation

## 1. FastAPI Backend Test Suite (`pytest`)

Covers:
- Health check and provider capability reporting (`test_health_and_providers.py`)
- Honest HTTP `503` response when a VTON provider is unconfigured (`test_health_and_providers.py`)
- Optional `X-API-Key` middleware enforcement (`test_health_and_providers.py`)
- Multi-garment flat-lay detection, transparent PNG cutout generation, bounding boxes, dominant colors, and corrupted-image rejection (`test_garment_extraction.py`)
- Strict physical layering order (`trousers → shirt → jacket`), best-effort footwear warnings, async job lifecycle, result download, and privacy `DELETE` cleanup (`test_tryon_pipeline.py`)
- Real HTTP queue & polling contract tests for **Fal.ai** and **Replicate** adapters via `httpx.MockTransport` (`test_tryon_pipeline.py`)
- Ephemeral local storage TTL auto-purge and path-traversal protection (`test_storage_ttl.py`)

Run:
```powershell
cd backend
.\.venv\Scripts\pytest.exe -v
```

## 2. Android Unit Test Suite (`JUnit`)

Covers:
- `ColorHarmonyEngineTest`: HSL color-wheel harmony scoring (neutral monochrome, complementary, analogous) and multi-layer outfit recommendations from wardrobe items.
- `SettingsAndLayeringTest`: Backend URL normalization, physical `VtonSlot` layering order, and terminal `TryOnJobStatus` transitions.

Run:
```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
cd android
.\gradlew.bat testDebugUnitTest --no-daemon
```

## 3. Manual End-to-End Verification Checklist

1. Import a multi-garment flat-lay photo in **Add Clothing** → verify individual transparent cutouts are created, editable, and saved to Room.
2. Open **My Wardrobe** → verify search, category chips, Fashion Collection chips, favourites, and multi-select.
3. Open **Person Capture** → switch between Full-Body & Upper-Body modes, verify lighting/pose guidance, capture & review photo, or pick a Virtual Model.
4. Select Shirt + Trousers + Jacket in **Outfit Selection** → verify layering summary & Colour Match badge → press **Try On**.
5. Verify **AI Processing** renders real backend stages (`Analyzing photograph` → `Detecting body position` → `Processing selected garments` → `Generating virtual outfit` → `Enhancing final image`).
6. On **Virtual Try-On Results** → drag Before/After slider, test full-screen pinch-to-zoom, side-by-side comparison, Save to Gallery, Share, and **Change Outfit** without recapturing.
7. Open **Live Preview** → verify `LIVE PREVIEW APPROXIMATION` label, garment switcher, and one-tap handoff to Photo-Based AI Try-On.
8. Open **Profile & Settings** → test backend health check, toggle auto-delete captures, and verify Delete All Personal Data.
