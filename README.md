# AuraPod Pro (`com.aurades.app`)

Apple iOS-inspired OLED Dark Mode companion app for **Aura fit D02** wireless earbuds, built with Kotlin, Jetpack Compose, Material 3, Jetpack DataStore, R8 release hardening, and an automated GitHub Releases OTA update system.

## Highlights

- **Apple iOS OLED Dark UX & Native Push Navigation** (`#000000` background, `#1C1C1E` cards, Khmer-safe typography, zero bottom sheets):
  - **Onboarding & Setup**: Glowing wireless earbud + animated soundwave, 3 interactive permission cards persisted offline via DataStore.
  - **Home (`AuraPod`)**: Dual-staggered pulsing radar, paired `Aura fit D02` (`37:E1:F5:19:48:91`) card with steady-width `Connect` loading spinner, and subtle `Preview Demo Mode` pill.
  - **Device Control (`Aura fit D02`)**: Glossy hero earbud, `Connected • 60% Battery` with native battery indicator, strictly mutually exclusive Sound Modes (`Natural` | `3D Spatial` | `AI Adaptive`), silent `AI Adaptive` mode (no banners) that locks the manual tuning rows with lock icons, a `UTILITIES & CARE` section (Safe Volume Limiter, Sleep Timer, Background Focus Sounds, Audio Balance & Speaker Cleaner), plus full-screen push sub-pages for `Sub-Bass`, `3D Surround Width`, `Vocal Clarity`, and `Microphone Boost`.
  - **App Settings**: `OLED Dark` theme, 5 circular Accent Color swatches, dedicated `Language` sub-page (**English ↔ ភាសាខ្មែរ**), `Audio Engine` toggles, and inline `Check for Updates`.
- **Hardened GitHub Releases Auto-Update System**:
  - Polls `https://api.github.com/repos/mrchanchanppth-pixel/AuraDES/releases/latest` on startup and manual check, comparing semantic `tag_name` against `BuildConfig.VERSION_NAME`.
  - Strictly validates HTTPS prefix `https://github.com/mrchanchanppth-pixel/AuraDES/releases/download/`, manually verifies every redirect hop against official GitHub HTTPS CDN hosts, checks APK ZIP header integrity, and launches Android's Package Installer via `FileProvider`.
- **Hardened Release Builds**:
  - R8 obfuscation & resource shrinking (`isMinifyEnabled = true`, `isShrinkResources = true`), `isDebuggable = false`, `android:allowBackup="false"`, strict Android data extraction rules, and HTTPS-only `network_security_config.xml`.

## Local Build & Tests

Requires Android SDK `compileSdk = 34`, `minSdk = 28`, and JDK 17.

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

## Production Release Signing Secrets

Add the following secrets in **GitHub Repository → Settings → Secrets and variables → Actions** to sign releases with your production keystore (if omitted, Gradle safely falls back to debug signing so builds never fail):

| Secret | Description |
| --- | --- |
| `KEYSTORE_BASE64` | Base64-encoded `.jks` keystore (`base64 -w 0 release.jks`) |
| `KEYSTORE_PASSWORD` | Keystore password |
| `KEY_ALIAS` | Key alias inside the keystore |
| `KEY_PASSWORD` | Private key password |

## Publishing a Global OTA Release

No manual tags are needed. **Every push to `main`** triggers GitHub Actions, which:

1. Sets `versionCode = 10000 + run_number` and `versionName = 1.0.<run_number>` in `app/build.gradle.kts`.
2. Runs unit tests and builds the hardened R8 release APK (signed with your secrets, or debug-key fallback).
3. Creates the GitHub Release `v1.0.<run_number>` marked **Latest** with `AuraPodPro-v1.0.<run_number>.apk` attached, so installed apps immediately prompt for the update.

```bash
git push origin main
```
