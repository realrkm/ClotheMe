---
name: clotheme-android-build
description: >-
  Build, test, and package debug or signed production release APKs for the
  ClotheMe multi-module Kotlin/Jetpack Compose Android application. Use when
  compiling Android changes, running JUnit tests, fixing Gradle/Hilt/Room
  issues, or producing a release APK.
---

# ClotheMe Android Build & Release Skill

## Required Toolchain

- **JDK**: JDK 17 (`C:\Program Files\Java\jdk-17`). Do **not** use JDK 27 with AGP 8.7.2 / Gradle 8.10.2.
- **Android SDK**: `compileSdk = 35`, `targetSdk = 35`, `minSdk = 26`.

## Module Map

- `:app` — Application shell, Navigation Compose, 10 screens, Hilt DI, Share Sheet receiver.
- `:core:model` — Pure Kotlin domain enums & data classes (`ClothingCategory`, `VtonSlot`, `TryOnResult`, etc.).
- `:core:designsystem` — Luxury Editorial Fashion Material 3 theme & reusable Compose components.
- `:core:database` — Room database (`ClotheMeDatabase`) with all 6 tables (`users`, `clothing_items`, `captured_persons`, `outfits`, `outfit_items`, `try_on_results`).
- `:core:network` — Retrofit/OkHttp `ClotheMeApi`, dynamic runtime base URL interceptor, DataStore `SettingsRepository`.
- `:core:ml` — On-device `ColorHarmonyEngine`, `OfflineGarmentProcessor`, and `CameraPoseAndQualityAnalyzer` (CameraX + MediaPipe Pose Landmarker).
- `:feature:live-tryon` — Isolated Experience B pose-anchored live preview module.

## Standard Commands (PowerShell)

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
cd d:\Projects\ClotheMe\android

# Run all unit tests
.\gradlew.bat testDebugUnitTest --no-daemon

# Build signed production release APK (requires signing.properties + keystore)
.\gradlew.bat assembleRelease --no-daemon
```

## Release Signing

`android/app/build.gradle.kts` reads `android/signing.properties` (gitignored). Never commit `.jks`, `.keystore`, or `signing.properties` to Git.
Output APK path: `android/app/build/outputs/apk/release/app-release.apk`.
