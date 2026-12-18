# Contributing

Bug reports, device-specific audio findings, documentation fixes, and focused code changes are welcome.

## Before opening a change

- Search existing issues and releases. Use the audio/device report form for playback, routing, Bluetooth, or microphone problems.
- For a large feature or a change to audio behavior, open an issue first to agree on the expected behavior and supported devices.
- Keep changes focused. For DSP changes, describe the affected mode, frequency range or control, headroom implications, and how the change was checked.
- Never commit signing keys, passwords, `.env` files, unredacted diagnostics, or private audio recordings.

## Development checks

The project uses JDK 17 and Android SDK 35. Android 12 (API 31) is the minimum supported platform. On a development machine with the Android SDK configured, run:

```bash
./gradlew testDebugUnitTest assembleDebug
```

On Windows, use `gradlew.bat` in place of `./gradlew`. Release assembly uses the repository's existing GitHub Actions signing configuration; do not copy signing secrets into local tracked files.

The APK release workflow runs on pushes to `main`, `v*` tags, and manual dispatch; it does not currently run automatically for pull requests. Maintainers can dispatch the separate emulator QA workflow when visual or device-size coverage is useful. Report which checks you ran and include relevant CI links in the pull request.

## Pull requests

- Explain the user-visible change and link the related issue, if any.
- Include screenshots for UI changes and relevant test coverage for behavior changes.
- Call out changes to audio routing, Android permissions, release signing, or CI. Avoid modifying release workflows or secret names unless the change specifically requires it.
- Confirm that logs and screenshots contain no credentials, personal data, device identifiers, or private media.
