# AuraPod Pro

<p align="center">
  <strong>Native Apple iOS-Style Companion App & Real-Time Hardware DSP Engine for Monster Aura fit D02</strong>
</p>

<p align="center">
  <a href="https://github.com/mrchanchanppth-pixel/AuraDES/releases/latest">
    <img src="https://img.shields.io/github/v/release/mrchanchanppth-pixel/AuraDES?label=Download%20Latest%20APK&color=0A84FF&style=for-the-badge" alt="Latest Release" />
  </a>
  <a href="https://github.com/mrchanchanppth-pixel/AuraDES/actions/workflows/build_apk.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/mrchanchanppth-pixel/AuraDES/build_apk.yml?branch=main&label=CI%20Build&style=for-the-badge" alt="CI Build" />
  </a>
  <img src="https://img.shields.io/badge/Android-12%20%E2%80%93%2015-30D158?style=for-the-badge" alt="Android 12-15" />
  <img src="https://img.shields.io/badge/Kotlin%20%2B%20Compose-Hardware%20DSP-1C1C1E?style=for-the-badge" alt="Kotlin Jetpack Compose" />
</p>

---

## Overview & Key Features

**AuraPod Pro** (`com.aurades.app`) is a lightweight, zero-latency Android companion app engineered specifically for **Monster Aura fit D02** wireless earbuds. It combines a native Apple iOS Dark Frosted Glassmorphism experience with a real-time Android `DynamicsProcessing` multi-stage hardware DSP engine and intelligent Discord/gaming microphone management.

### Visual Experience (Native iOS 1:1 OLED Design)
- **Frosted Dark Glassmorphism:** Translucent layered dark-frost cards (`#2C2C2E` → `#161618`) with `1dp` specular rim highlights, `0.5dp` translucent dividers, and a subtle ambient OLED backdrop.
- **Interactive 3D Orbiting Dual-Earbud Showcase:** Angled Monster Aura fit D02 earbuds with continuous zero-gravity levitation, a fluid 1.2-second **3D orbital swirl** on Sound Mode transitions, and live stereo frequency wave ribbons flowing between Left and Right.
- **Milky Frosted-Glass 4-Tab Sound Mode Slider & Native Capsule Sliders:** Spring-animated translucent frosted indicator pill (`Natural | 3D Spatial | AI Adaptive | Sub-Bass 3D`), clean circular-thumb Apple capsule sliders, smart preset locking for studio modes, and a sleek ~1s animated launch splash screen.
- **Bilingual Interface:** Instant runtime language switching between **English** and **ភាសាខ្មែរ (Khmer)** with zero restart required.

### Real-Time AI Smart Audio DSP Engine
Powered by an Android 15 AIDL-safe multi-stage **`PreEQ (10-Band) → Multi-Band Compressor (3-Band) → Soft-Knee Limiter`** pipeline with **zero-click in-place band updates** (never tearing down live media sessions):
- **`Natural`:** Pure flat `0.0 dB` reference with transparent unity MBC and Limiter off (auto-engaging soft peak protection only if manual sub-bass is pushed to extreme levels), unlocking all manual tuning sliders (`Sub-Bass`, `3D Surround Width`, `Vocal Clarity`).
- **`3D Spatial` (Holographic AirPods Pro+ Stage):** Surgical anti-mud trim (`250 Hz -2.5 dB`), expansive presence & air (`2k–16k Hz`), and gentle mastering MBC so music, movies, and gaming footsteps sound crisp and spacious.
- **`AI Adaptive` (Real-Time Content-Aware Clarity):** Lightweight damped FFT spectral energy analyzer smoothly morphing (~400 ms zero-pump transitions) between **Speech / Gaming Focus** and **Music / Media Richness**, with automatic fallback to a calibrated adaptive curve on restricted Android 15 sessions.
- **`Sub-Bass 3D` (Velvety Subwoofer Punch + Anti-Mud Protection):** Deep chest-thump low end (`31 Hz +10 dB`, `62 Hz +9 dB`), velvety low-band MBC, deep `-4.5 dB @ 250 Hz` anti-mud scoop, crisp vocal separation, and a `-2.5 dB` soft-knee Limiter for zero distortion on the 13 mm dynamic driver.

### Smart Distance Auto-Switch Microphone (Discord / Gaming Calls)
- Solves muffled Bluetooth HFP microphone audio on **Discord, Messenger, Telegram, and mobile games**:
  - **`Auto (Distance)`:** Monitors Bluetooth RSSI with hysteresis (`>= -65 dBm` Near Phone, `<= -70 dBm` confirmed over `1.5s` Away). Near your phone (`< 1.5 m`), call audio stays in your earbuds while voice input uses your phone's crisp built-in bottom microphone; walking away (`> 2 m`) seamlessly hands voice capture to the earbud mic without dropping the call.
  - **`Phone Mic` / `Earbud Mic`:** Manual lock options with a live status pill (`Near Phone • Phone Mic Active` / `Away • Earbud Mic Active`) inside **Microphone Boost**.
  - Strictly protects AAC Stereo A2DP music playback whenever no voice call is active, plus includes real-time low-latency **Sidetone** monitoring (`Normal`, `Clear Voice`, `Outdoor ENC`) with automatic A2DP restoration.

### Utilities, Care & Diagnostics
- **Connection-Gated Foreground Service:** Persistent DSP & status notification activate strictly when Bluetooth is ON and **Monster Aura fit D02** is connected — never processing phone speakers.
- **Safe Volume Limiter:** Strict `floor()` volume ceiling enforcement (`70%–100%`) across hardware buttons and earbud touch controls.
- **Sleep Timer:** Foreground countdown service (`15m`, `30m`, `45m`, `1h`) that cleanly pauses Spotify, YouTube, and active media at `00:00`.
- **Background Focus Sounds + Custom Upload:** Warm, hiss-free procedural ambient soundscapes (`Soft Rain`, `Deep Brown Noise`, `Ocean Waves`, `Night Breeze`) plus persistent custom audio file import (`MP3`, `WAV`, `M4A`, `OGG`, `FLAC`).
- **Audio Balance & 165 Hz Speaker Cleaner:** Real per-channel Left/Right Stereo Balance plus a 15-second click-free 165 Hz acoustic moisture/dust ejection pulse.
- **Audio Engine Diagnostics & Built-In OTA Updater:** Full-screen health inspector + 50-line live diagnostic terminal and HTTPS-verified GitHub Releases in-app updater.

---

## Hardware & System Compatibility

| Component | Supported Specification |
| --- | --- |
| **Target Earbuds** | **Monster Aura fit D02** (13 mm dynamic driver, 32 Ω, Bluetooth TWS) |
| **Android OS** | **Android 12 – Android 15** (minSdk 28, verified on **Vivo Y21d / Funtouch OS 15**) |
| **DSP Architecture** | `DynamicsProcessing` strictly `10 Pre-EQ + 3 MBC = 13` bands (`<= 16` for Android 15 AIDL stability) |
| **Package ID** | `com.aurades.app` |

---

## Download & Installation

### 1. Download the Latest Signed APK (Recommended)
👉 **[Download Latest AuraPod Pro APK (GitHub Releases)](https://github.com/mrchanchanppth-pixel/AuraDES/releases/latest)**

*(Alternative: download the latest CI build artifact directly from [GitHub Actions → AuraPod Pro Auto Release](https://github.com/mrchanchanppth-pixel/AuraDES/actions/workflows/build_apk.yml).)*

### 2. Install on Android
1. Download `AuraPodPro-v1.0.x.apk` to your Android phone.
2. Tap the downloaded APK file.
3. If prompted, tap **Settings → Allow from this source** (*Install unknown apps*), then tap **Install**.
4. Future releases will automatically notify you inside the app via **Software Update** (or manually under **App Settings → Check for Updates**).

---

## One-Time Setup & Usage Guide

### Step 1: Complete the First-Launch Permission Gate
On first launch, AuraPod Pro verifies three real Android OS permissions before unlocking:
1. **Nearby Devices (Bluetooth)** — Detects `Monster Aura fit D02`, live battery %, and active audio codec.
2. **Live Status Notification** — Shows the active Sound Mode notification only while earbuds are connected.
3. **Unrestricted Background Audio** — Prevents Android 15 / Funtouch OS battery savers from stopping DSP when the screen turns off.

Tap **Allow & Enable** to step through each native Android dialog, then tap **Continue to AuraPod**.

### Step 2: Optional 1-Time ADB `DUMP` Grant (Recommended on Vivo / Oppo Android 15)
Many Android 15 OEMs (including **Vivo Funtouch OS 15**) block third-party audio effects on Global Output Mix `session=0` (`Error: -3`). Granting the standard `DUMP` permission once via USB lets AuraPod Pro discover and attach hardware DSP directly to **YouTube, TikTok, Spotify, Telegram, Chrome, and games** (the same method used by Wavelet & Poweramp Equalizer):

1. Enable **Developer Options** and **USB Debugging** on your phone and connect it to a PC with ADB.
2. Run this single command:
   ```bash
   adb shell pm grant com.aurades.app android.permission.DUMP
   ```
3. Open **AuraPod Pro → ⚙️ App Settings → Audio Engine Diagnostics** and confirm **`DUMP Session Discovery: Granted (Active)`**. This grant persists across app updates and device reboots.

### Step 3: Daily Usage Recommendations
- **Sound Modes:**
  - Use **`Natural`** for uncolored reference audio or custom manual tuning of Sub-Bass, 3D Surround Width, and Vocal Clarity.
  - Use **`3D Spatial`** for wide concerts, movies, and spatial FPS gaming footsteps.
  - Use **`AI Adaptive`** for everyday mixed listening (podcasts, voice chat, YouTube, and music).
  - Use **`Sub-Bass 3D`** for deep, velvety chest-thump bass with crystal-clear vocals.
- **Crystal-Clear Discord & Gaming Calls:**
  1. Open **Microphone Boost** inside AuraPod Pro.
  2. Under **Smart Distance Mic**, select **`Auto (Distance)`** (or **`Phone Mic`** if you sit at your desk/gaming setup).
  3. Inside **Discord → Voice & Video**, enable **Krisp Noise Suppression** — Discord now receives crisp, full-bandwidth audio from your phone's bottom mic while game & teammate audio stays in your Monster Aura fit D02 earbuds.
- **Focus Sounds:** Open **Background Focus Sounds** to play warm offline ambient textures or tap **Add Audio File** to import and loop your own `MP3`/`WAV`/`M4A`/`OGG`/`FLAC` tracks.

---

## Quick Troubleshooting & FAQ

- **DSP stops when the screen turns off on Vivo / Funtouch OS 15:**
  Verify **Unrestricted** battery usage is enabled for AuraPod Pro under *Android Settings → Apps → AuraPod Pro → Battery*, and keep **Background Service** enabled in App Settings.
- **YouTube / TikTok aren't affected while Spotify works:**
  Your device blocks Global Session `0` (`Error: -3`). Run the 1-time ADB command in **Step 2** above and confirm active player sessions appear in **App Settings → Audio Engine Diagnostics**.
- **Battery percentage shows `"Connected"` without a `%` number:**
  AuraPod Pro never fakes battery numbers; some Android builds broadcast Bluetooth battery updates only after the first media or HFP handshake. Re-seating the earbuds or toggling Bluetooth usually populates the live percentage.
- **How do I test my microphone without degrading music playback?**
  Toggle **Sidetone** inside **Microphone Boost** (`RECORD_AUDIO` is requested only on demand). Turning Sidetone off or leaving the screen immediately tears down capture and restores AAC Stereo A2DP.

---

## Building From Source & Automated Releases

Requires **JDK 17** and Android SDK (`compileSdk = 34`, `minSdk = 28`).

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

### Automated GitHub Releases (`.github/workflows/build_apk.yml`)
Every push to `main`, `v*` version tag, or manual workflow dispatch automatically:
1. Runs all JVM unit tests (`./gradlew testDebugUnitTest`).
2. Verifies the debug build (`./gradlew assembleDebug`).
3. Builds the hardened, R8-obfuscated, signed release APK (`./gradlew assembleRelease`).
4. Uploads the APK workflow artifact and publishes/updates the **Latest GitHub Release** (`AuraPodPro-v1.0.<run_number>.apk`) with clean user-facing release notes for the in-app OTA updater.

Production release signing uses 4 repository secrets under **Settings → Secrets and variables → Actions**:
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`.
