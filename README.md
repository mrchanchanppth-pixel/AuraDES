# AuraPod Pro

[![Latest release](https://img.shields.io/github/v/release/mrchanchanppth-pixel/AuraDES?label=Latest%20APK)](https://github.com/mrchanchanppth-pixel/AuraDES/releases/latest)
[![APK workflow](https://img.shields.io/github/actions/workflow/status/mrchanchanppth-pixel/AuraDES/build_apk.yml?branch=main&label=APK%20build)](https://github.com/mrchanchanppth-pixel/AuraDES/actions/workflows/build_apk.yml)
[![Android 12+](https://img.shields.io/badge/Android-12%2B-3DDC84?logo=android&logoColor=white)](#compatibility-and-hardware-notes)

AuraPod Pro is an Android companion app for Monster Aura Fit D02 earbuds. It combines Bluetooth device information, audio controls, sound profiles, microphone utilities, and diagnostics in a Kotlin and Jetpack Compose app.

## Features

- **Four sound modes:** Natural with manual sub-bass, width, and vocal controls; 3D Spatial; AI Adaptive; and Sub-Bass 3D.
- **Session-based audio processing:** 12-band pre-EQ, three-band multiband compression, output limiting, and optional Android Virtualizer processing where the device exposes a usable audio session.
- **AI Adaptive:** offline YAMNet scene classification through LiteRT when the model and audio capture are available, with a heuristic FFT fallback.
- **Bluetooth tools:** connection and codec status for supported devices, plus a distance-assisted microphone selector for supported call routes.
- **Utilities:** safe-volume controls, sleep timer, focus sounds, stereo balance, speaker-cleaning tone, diagnostics, and release updates.
- **English and Khmer interface.**

## Architecture

```mermaid
flowchart LR
  UI[Compose screens] --> VM[AuraPodViewModel]
  VM --> Prefs[PreferencesRepository]
  VM --> Service[AuraAudioService]
  Bluetooth[BluetoothDeviceMonitor] --> VM
  Service --> Engine[AuraAudioEngine]
  Engine --> Tuning[AuraDspTuning]
  Engine --> AndroidFX[Android DynamicsProcessing and Virtualizer]
  Analyzer[AiAdaptiveSpectrumAnalyzer] --> Classifier[YAMNet or FFT fallback]
  Classifier --> Engine
```

Compose screens and `AuraPodViewModel` handle the app interface and user state. `PreferencesRepository` persists settings. `AuraAudioService` manages the connection-gated foreground service; `AuraAudioEngine` discovers and manages audio-effect sessions using profiles from `AuraDspTuning`. `AiAdaptiveSpectrumAnalyzer` feeds scene estimates into that engine. Separate services handle sleep timer and focus audio behavior.

## Compatibility and hardware notes

| Item | Current configuration |
| --- | --- |
| Minimum Android version | Android 12 (API 31) |
| Compile / target SDK | 35 / 35 |
| Release native ABI | `arm64-v8a` |
| Primary target | Monster Aura Fit D02 earbuds |
| Application ID | `com.aurades.app` |

Audio effects depend on Android's audio-session APIs and the device's audio route. OEM firmware can block or limit session discovery, global-output processing, Virtualizer support, Bluetooth codec reporting, or background services. As a result, the same mode may behave differently across phones, Android versions, players, and call routes. The app does not bypass Android or OEM safe-volume policies.

AI classification requires audio capture access to be available to the analyzer. The YAMNet model is fetched by the build when absent and is not stored in Git; if it is unavailable or capture is restricted, the app can use the heuristic fallback. Microphone routing and distance estimates also depend on Android permissions, Bluetooth route behavior, and radio conditions.

Use **Audio Engine Diagnostics** to see which sessions and effects the current device exposes. Treat optional developer-assisted session discovery as device-specific setup, not a requirement for every phone.

## Download and install

1. Open [the latest GitHub Release](https://github.com/mrchanchanppth-pixel/AuraDES/releases/latest) and download the `AuraPodPro-*.apk` asset.
2. Open the APK on your Android device and allow installation from that source if Android prompts you.
3. Launch AuraPod Pro, grant the requested Bluetooth and notification permissions, and connect the supported earbuds.

The app's update screen also checks the official GitHub Releases API. Only install APKs from the repository's Releases page.

## Build and CI

For development, use JDK 17 and Android SDK platform 35. The Gradle wrapper is included.

```bash
./gradlew testDebugUnitTest assembleDebug
```

On Windows, use `gradlew.bat` instead of `./gradlew`. Release builds are arm64-only and minified with R8.

The **AuraPod Pro Auto Release** workflow runs on pushes to `main`, `v*` tags, and manual dispatch. It runs JVM unit tests, builds the debug APK, builds the hardened release APK, uploads a 90-day workflow artifact, and creates or updates the GitHub `latest` Release. Therefore, a documentation-only push to `main` also triggers the existing APK release workflow. Production signing uses the repository's existing GitHub Actions secrets; keep their values and all keystore material out of commits and issue reports.

The separate **Multi-Screen Emulator QA** workflow covers compact phone, Vivo Y21d-sized, and tablet layouts. It can be dispatched manually; pushes that change its workflow or `app/src/androidTest/` also trigger it.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for development checks, pull request guidance, and audio/device reporting details. Use the issue forms for [bugs](https://github.com/mrchanchanppth-pixel/AuraDES/issues/new?template=bug_report.yml), [features](https://github.com/mrchanchanppth-pixel/AuraDES/issues/new?template=feature_request.yml), or [audio and device reports](https://github.com/mrchanchanppth-pixel/AuraDES/issues/new?template=audio_device_report.yml).

## Roadmap

- Expand real-device coverage across Android OEMs, Bluetooth routes, and supported earbuds.
- Continue adding regression coverage for session recovery, mode changes, and audio-device reports.
- Improve diagnostics and contributor guidance as device compatibility findings are collected.

## License status

No license has been selected or approved for AuraPod Pro's first-party source. Until the owner makes that choice and adds a license, do not assume permission to reuse or redistribute this project. GitHub's [licensing guidance](https://docs.github.com/en/repositories/managing-your-repositorys-settings-and-features/customizing-your-repository/licensing-a-repository) explains the effect of publishing a repository without a license. Third-party libraries and the YAMNet model remain subject to their respective terms.
