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
  <img alt="VTON" src="https://img.shields.io/badge/VTON-Fal.ai%20%7C%20Gemini%20%7C%20Replicate%20%7C%20HF%20%7C%20CUDA-191716?style=for-the-badge&logo=pytorch&logoColor=B8955A" />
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
        FAL["Fal.ai (FASHN v1.5)"]
        GEM["Google Gemini (2.5 Flash Image)"]
        REP["Replicate (IDM-VTON)"]
        HF["Hugging Face ZeroGPU"]
        GPU["Self-Hosted CUDA / LAN Worker"]
    end

    UI --> CAM
    UI --> ML
    UI --> DB
    UI --> NET
    NET -->|HTTPS Multipart| EXT
    NET -->|HTTPS Async Jobs| JOBS
    JOBS --> PIPE
    PIPE --> FAL
    PIPE --> GEM
    PIPE --> REP
    PIPE --> HF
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
- **5 Pluggable VTON Providers**:
  - **Fal.ai (`fal`)**: `fal-ai/fashn/tryon/v1.5` — highest studio fidelity for fabric drape, logos, and collars.
  - **Google Gemini (`gemini`)**: `gemini-2.5-flash-image` — photorealistic all-slot try-on (including shoes & accessories) via Google AI Studio.
  - **Self-Hosted CUDA GPU Worker (`self_hosted`)**: PyTorch/Diffusers `CatVTON` / `IDM-VTON` via `backend/worker/Dockerfile.gpu` or free **Google Colab T4 GPU** (`backend/worker/ClotheMe_CUDA_GPU_Worker.ipynb`), with an automatic Local LAN CPU silhouette-fitting fallback on CPU-only PCs.
  - **Replicate (`replicate`)**: Hosted `IDM-VTON` predictions API.
  - **Hugging Face ZeroGPU (`huggingface`)**: Free-tier `yisol/IDM-VTON` Space via `gradio_client` (add free `HF_TOKEN` for higher quota).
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
│   │   ├── providers/              # Fal.ai, Google Gemini, Replicate, HF ZeroGPU, Self-Hosted adapters
│   │   └── services/               # Sequential layering pipeline, extractor, job manager, TTL store
│   ├── worker/                     # Standalone PyTorch CUDA / LAN CPU worker, Dockerfile.gpu & Colab notebook
│   ├── tests/                      # Pytest unit & HTTP contract test suite (13 tests)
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

# Configure your VTON provider in backend/.env
copy .env.example .env
# Set VTON_DEFAULT_PROVIDER=fal (with FAL_KEY), gemini (with GEMINI_API_KEY),
# replicate (with REPLICATE_API_TOKEN), huggingface (with optional HF_TOKEN),
# or self_hosted (with SELF_HOSTED_WORKER_URL).
# Optional: set VTON_FORCE_DEFAULT_PROVIDER=true to switch providers server-side without rebuilding the APK.

# Run tests (13 tests)
.\.venv\Scripts\pytest.exe -v

# Start the API server on all LAN interfaces
.\.venv\Scripts\uvicorn.exe app.main:app --host 0.0.0.0 --port 8000 --reload
```

Interactive OpenAPI docs will be available at `http://localhost:8000/docs`.

### 2. Connect Your Physical Android Phone (LAN or USB)

> **Important:** The default `http://10.0.2.2:8000/` URL only works on the **Android Emulator**. On a **physical phone**, open **Profile → AI Processing Engine** in ClotheMe and use one of:
- **Over Wi-Fi LAN**: `http://<YOUR_PC_LAN_IP>:8000/` (e.g., `http://192.168.100.12:8000/`), ensuring both devices are on the same Wi-Fi network.
- **Over USB (Bypasses Windows Firewall)**: run `adb reverse tcp:8000 tcp:8000` on your PC, then set Backend Base URL to `http://127.0.0.1:8000/`.

### 3. Self-Hosted NVIDIA CUDA GPU Worker (Colab T4 or Docker)

- **Free Google Colab NVIDIA T4 GPU**: Upload [`backend/worker/ClotheMe_CUDA_GPU_Worker.ipynb`](backend/worker/ClotheMe_CUDA_GPU_Worker.ipynb) to Google Colab (*Runtime → T4 GPU*), run all cells, and paste the printed `https://....trycloudflare.com` URL into `SELF_HOSTED_WORKER_URL` in `backend/.env`.
- **Dedicated CUDA GPU Server (RunPod / AWS / LAN GPU PC)**:
  ```bash
  cd backend
  docker build -f worker/Dockerfile.gpu -t clotheme-gpu-worker .
  docker run --gpus all -p 8001:8001 -e CLOTHEME_GPU_MODEL_ID=zhengchong/CatVTON clotheme-gpu-worker
  ```
- **CPU-Only LAN Fallback**: Running `uvicorn worker.gpu_worker:app --host 0.0.0.0 --port 8001` on a CPU-only PC automatically activates fast silhouette-aligned garment fitting (`CLOTHEME_ALLOW_CPU_FALLBACK=true`) with zero cloud dependencies (note: use a CUDA GPU or commercial API for photorealistic fabric drape).

### 4. Build & Run the Android Application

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
