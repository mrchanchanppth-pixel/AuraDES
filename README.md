# AuraPod Pro (`com.aurades.app`)

Apple iOS-inspired OLED Dark Mode companion app for **Aura fit D02** wireless earbuds, built with Kotlin, Jetpack Compose, Material 3, DataStore, and an automatic GitHub OTA Force Update system.

## Highlights

- **4 Interactive Apple iOS Dark Mode Screens** (`#000000` pure OLED black, `#1C1C1E` `16.dp` grouped cards, `#2C2C2E` hairline dividers, spring-physics animations):
  1. **Onboarding & Setup**: Glowing wireless earbud + animated soundwave graphic, 3 interactive permission cards (`Nearby Devices`, `Audio Processing`, `Live Sound Analyzer`), persisted via Jetpack DataStore.
  2. **Disconnected / Scanning**: Pulsing 3-ring radar around a dimmed earbud silhouette, live scanning indicator, **Paired Devices** card for `Aura fit D02` (`37:E1:F5:19:48:91`) with 0.8s simulated Connect flow, and **Preview Demo Mode**.
  3. **Connected Headphone Settings**: Levitating glossy black earbud hero with ambient glow, green 60% battery indicator, 3-tab sliding segmented control (`Natural` | `3D Spatial` | `AI Adaptive`), **AI Auto-Tune** live genre badge, interactive tuning modal bottom sheets (`Sub-Bass` with quick presets, `3D Surround Width`, `Vocal Clarity`, `Microphone Boost` + `Sidetone`), device rename dialog, and **Forget This Device**.
  4. **App Settings & Customization**: Dynamic 5-color Accent picker (`iOS Blue`, `Emerald Green`, `Sunset Orange`, `Royal Purple`, `Crimson Red`), instant **English ↔ ភាសាខ្មែរ (Khmer)** translation, **Audio Engine** controls, **Check for Updates**, **Preview Force Update Modal**, and **Reset Onboarding**.
- **GitHub In-App Force Update (OTA)**:
  - Polls `https://raw.githubusercontent.com/mrchanchanppth-pixel/AuraDES/main/version.json` on startup and on manual check.
  - Displays a non-dismissible full-screen dimmed Apple-style update modal whenever `latestVersionCode > BuildConfig.VERSION_CODE`, downloads the APK with live 0%–100% progress, and launches Android's Package Installer via `FileProvider`.
- **Automated CI APK Builds**:
  - `.github/workflows/build_apk.yml` automatically runs unit tests and builds `app-debug.apk` on every push to `main` using JDK 17 (Temurin) and uploads it as a downloadable artifact.

## Build Requirements

- Android SDK `compileSdk = 34`, `minSdk = 28`
- JDK 17 (Temurin / OpenJDK)

```bash
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## Triggering an OTA Force Update

1. Increment `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Build and upload `app-debug.apk` to a GitHub Release tag (e.g., `v1.1.0`).
3. Update `version.json` in the repository root (`latestVersionCode`, `latestVersionName`, `apkDownloadUrl`, `releaseNotes`) and push to `main`.
