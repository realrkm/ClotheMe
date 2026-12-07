<p align="center">
  <img src="docs/assets/clotheme-hero-banner.png" alt="ClotheMe — AI-Powered Virtual Clothing Try-On Android Application" width="100%" />
</p>

<h1 align="center">ClotheMe — AI-Powered Virtual Clothing Try-On</h1>

<p align="center">
  <strong>A privacy-first, luxury editorial Android Virtual Fitting Room powered by Jetpack Compose, CameraX, MediaPipe, and a pluggable FastAPI AI Virtual Try-On Engine.</strong>
</p>

<p align="center">
  <img alt="Android" src="https://img.shields.io/badge/Android-API%2026%E2%80%9335-191716?style=for-the-badge&logo=android&logoColor=B8955A" />
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.0.21-191716?style=for-the-badge&logo=kotlin&logoColor=B8955A" />
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-191716?style=for-the-badge&logo=jetpackcompose&logoColor=B8955A" />
  <img alt="FastAPI" src="https://img.shields.io/badge/FastAPI-Python%203.12+-191716?style=for-the-badge&logo=fastapi&logoColor=B8955A" />
  <img alt="PyTorch" src="https://img.shields.io/badge/VTON-Fal.ai%20%7C%20Replicate%20%7C%20PyTorch-191716?style=for-the-badge&logo=pytorch&logoColor=B8955A" />
</p>

---

## Overview

**ClotheMe** transforms a smartphone into an AI-powered virtual fitting room. Users can import clothing photographs (flat-lays, mannequins, models, or shared shopping images), automatically extract individual garments with transparent backgrounds into an offline-capable Digital Wardrobe, capture a guided full-body or upper-body photograph with CameraX + MediaPipe, and generate photorealistic layered try-on results that preserve their face, skin tone, hairstyle, and body proportions.

<p align="center">
  <img src="docs/assets/clotheme-pipeline-illustration.png" alt="ClotheMe 4-Stage Virtual Try-On Pipeline" width="100%" />
</p>

---

## System Architecture

ClotheMe uses a **hybrid on-device + cloud AI architecture**: lightweight pose estimation, lighting quality validation, colour harmony, offline garment cutouts, and private Room storage run directly on Android, while computationally intensive photorealistic virtual try-on inference runs through a stateless, privacy-first **FastAPI** backend with pluggable GPU providers.

```mermaid
flowchart LR
    subgraph Android["Android App (Kotlin + Jetpack Compose + Material 3)"]
        UI["10 Core Screens + Live Preview"]
        CAM["CameraX + MediaPipe Pose & Lighting"]
        ML["Offline Cutout + HSL Colour Harmony"]
        DB[("Room DB + App-Private Files")]
        NET["Retrofit / OkHttp + Dynamic URL"]
    end

    subgraph Backend["FastAPI AI Backend (Stateless & TTL-Purged)"]
        EXT["Multi-Garment Extraction & Classification"]
        PIPE["Sequential Layering Pipeline\nBottoms → Inner Top → Outerwear"]
        JOBS["Async Job Manager + Real Stage Polling"]
        STORE[("Ephemeral TTL Storage")]
    end

    subgraph Providers["Pluggable VTON Providers"]
        FAL["Fal.ai (FASHN / CatVTON)"]
        REP["Replicate (IDM-VTON)"]
        GPU["Self-Hosted PyTorch CUDA Worker"]
    end

    UI --> CAM
    UI --> ML
    UI --> DB
    UI --> NET
    NET -->|HTTPS Multipart| EXT
    NET -->|HTTPS Async Jobs| JOBS
    JOBS --> PIPE
    PIPE --> FAL
    PIPE --> REP
    PIPE --> GPU
    JOBS --> STORE
```

---

## Key Features

### 1. Hybrid AI Clothing Import & Extraction
- Import from **Gallery**, **Camera**, or **Android Share Sheet** (Shopping Integration from external apps).
- FastAPI detects multiple garments in a single photograph (flat-lay, mannequin, model, or outfit), removes backgrounds into **transparent PNG cutouts**, classifies into **15 categories** (T-shirts, Shirts, Blouses, Trousers, Jeans, Shorts, Skirts, Dresses, Jackets, Coats, Suits, Sweaters, Hoodies, Shoes, Accessories), and extracts dominant hex colours.
- Automatic **offline on-device fallback** (`OfflineGarmentProcessor`) so wardrobe import works even without internet access.
- Manual rename, re-categorize, remove, brand, and collection tagging before saving.

### 2. Digital Wardrobe & Editorial Styling
- 2-column image gallery with **search**, **15 category filters**, **6 Fashion Collections** (*Casual, Formal, Business, Sportswear, Evening Wear, Traditional Wear*), **favourites**, and **multi-select** outfit assembly.
- **Colour Matching & Rule-Based Outfit Recommendations** (`ColorHarmonyEngine`) scoring monochrome, neutral-anchor, analogous, and complementary combinations from extracted dominant colours.

### 3. Intelligent Person Capture & Virtual Model Mode
- **CameraX + MediaPipe Pose Landmarker** with **Full-Body** and **Upper-Body** capture modes.
- Live human-body silhouette overlay, real-time lighting quality checks (`Too Dark` / `Optimal` / `Overexposed`), front/rear switching, flash control, and capture review/retake confirmation.
- **Virtual Model Mode** for users who prefer to test outfits on consented model photographs.

### 4. Layered AI Virtual Try-On Engine
- **Sequential physical layering**: automatically sorts garments `Bottoms → Dress/Suit → Inner Top → Outerwear` so jackets always render *over* shirts.
- **Pluggable providers**: Fal.ai (`fal-ai/fashn/tryon/v1.5`), Replicate (`IDM-VTON`), and a standalone **Self-Hosted PyTorch/Diffusers GPU Worker** (`backend/worker/gpu_worker.py`).
- **Honest progress & failure handling**: displays real backend stages (`Analyzing photograph` → `Detecting body position` → `Processing selected garments` → `Generating virtual outfit` → `Enhancing final image`) with real pass counters and cancellation—never fabricated percentages or fake static images.

### 5. Interactive Results & Live Preview Approximation
- **Before-and-After comparison slider**, full-screen **pinch-to-zoom**, **Side-by-Side Multiple Outfit Comparison**, **Swap single garment** without recapturing, **Regenerate**, **Save to Gallery**, **Favourites**, and **Share**.
- **Experience B (`:feature:live-tryon`)**: isolated CameraX + MediaPipe pose-anchored live 2D garment preview clearly labelled `LIVE PREVIEW APPROXIMATION`, with one-tap capture handoff to photorealistic photo-based AI try-on.

### 6. Privacy-First Design
- Local-first Room database and app-private file storage (`android:allowBackup="false"`).
- Optional **Auto-delete captures after try-on** and one-tap **Delete All Personal Data**.
- Backend immediately purges job artifacts upon client `DELETE` or automatically after `EPHEMERAL_TTL_SECONDS`.

---

## Project Structure

```text
ClotheMe/
├── android/                        # Multi-module Kotlin + Jetpack Compose project
│   ├── app/                        # Main app: Hilt DI, NavHost, 10 screens, Share Sheet
│   ├── core/
│   │   ├── model/                  # Domain models, 15 clothing categories, VtonSlot layering
│   │   ├── designsystem/           # Luxury Editorial Material 3 theme (Light & Dark)
│   │   ├── database/               # Room DB (6 entities + DAOs)
│   │   ├── network/                # Retrofit/OkHttp API, dynamic runtime URL, DataStore
│   │   └── ml/                     # MediaPipe pose/lighting analyzer, offline cutout, colour engine
│   └── feature/
│       └── live-tryon/             # Isolated Experience B live pose-anchored preview module
├── backend/                        # Python FastAPI AI Processing API
│   ├── app/
│   │   ├── api/                    # Health, garment extraction, async try-on job routes
│   │   ├── models/                 # Strict Pydantic v2 schemas
│   │   ├── providers/              # Pluggable Fal.ai, Replicate, Self-Hosted GPU adapters
│   │   └── services/               # Sequential layering pipeline, extractor, job manager, TTL store
│   ├── worker/                     # Standalone PyTorch/Diffusers CUDA GPU worker + Dockerfile.gpu
│   ├── tests/                      # Pytest unit & HTTP contract test suite
│   ├── Dockerfile
│   └── .env.example
├── docs/                           # API docs, APK build guide, testing guide, illustrations
│   ├── assets/
│   ├── API.md
│   ├── APK_BUILD.md
│   └── TESTING.md
└── .agents/skills/                 # Reusable AI agent skills for backend, Android, and VTON pipeline
```

---

## Quick Start

### 1. Run the FastAPI AI Backend

```powershell
cd backend
python -m venv .venv
.\.venv\Scripts\pip.exe install -r requirements.txt

# Configure your VTON provider key (Fal.ai, Replicate, or Self-Hosted GPU Worker)
copy .env.example .env
# Edit .env and set FAL_KEY=<your-fal-key>

# Run tests
.\.venv\Scripts\pytest.exe -v

# Start the API server
.\.venv\Scripts\uvicorn.exe app.main:app --host 0.0.0.0 --port 8000 --reload
```

Interactive OpenAPI docs will be available at `http://localhost:8000/docs`.

### 2. Build & Run the Android Application

Requires **JDK 17** and **Android SDK API 35**.

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
cd android

# Run unit tests
.\gradlew.bat testDebugUnitTest --no-daemon

# Build signed production release APK
.\gradlew.bat assembleRelease --no-daemon
```

> See [docs/APK_BUILD.md](docs/APK_BUILD.md) for keystore generation & signing instructions, [docs/API.md](docs/API.md) for full endpoint documentation, and [docs/TESTING.md](docs/TESTING.md) for test suites and QA checklists.

---

## Agent Skills

This repository ships with discoverable workspace skills in `.agents/skills/` for future AI coding agents:
- **`clotheme-backend-dev`** — Running, testing, and extending FastAPI VTON providers.
- **`clotheme-android-build`** — JDK 17 Gradle builds, module layout, unit tests, and signed APK packaging.
- **`clotheme-vton-pipeline`** — Sequential garment layering rules, honest stage polling, and privacy TTL contracts.
