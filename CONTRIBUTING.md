# Contributing to Stickered

Thanks for your interest in improving Stickered! Bug reports, fixes, translation improvements,
documentation updates, and focused feature contributions are all welcome.

By participating in this project, you agree to follow the [Code of Conduct](CODE_OF_CONDUCT.md).
All contributions are accepted under the project's [MIT License](LICENSE).

## Development setup

### Requirements

- JDK 17 or newer (JDK 21 is used in development).
- Android SDK Platform 36 and Build-Tools 36.1.0 (Android Studio or the standalone command-line tools).
- An Android device or emulator running Android 8.0 (API 26) or newer for manual testing.
- Git.

### Configure the Android SDK

Gradle finds the SDK through the `ANDROID_HOME` or `ANDROID_SDK_ROOT` environment variable. If you
prefer a local configuration file, create an untracked `local.properties` in the project root:

```properties
# Windows (escape backslashes or use forward slashes)
sdk.dir=C:/Android/Sdk
# macOS / Linux
# sdk.dir=/opt/android-sdk
```

`local.properties` contains machine-specific paths and is ignored by Git. Never commit it, signing
keys, keystores, API keys, or other secrets.

## Build, test, and lint

Use the Gradle wrapper from the project root. On Windows use `gradlew.bat`; on macOS/Linux use
`./gradlew`.

```powershell
# Unit tests
.\gradlew.bat :app:testDebugUnitTest

# Debug APK
.\gradlew.bat :app:assembleDebug

# Android lint
.\gradlew.bat :app:lintDebug

# Everything CI runs
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. It installs alongside the
release build with application ID `com.stickered.app.debug`.

Release builds are minified with R8 and shrink resources:

```powershell
.\gradlew.bat :app:assembleRelease
```

The release APK is unsigned (`app-release-unsigned.apk`). Signing it is the responsibility of the
person distributing the build; never commit signing credentials.

## What to test manually

Unit tests cover the animated WebP container/remuxer and the Spanish/English string translator.
When changing UI, media, or WhatsApp handoff code, also verify on a device where possible:

- Static and animated sticker creation, including the size limits (100 KB static, 500 KB animated).
- Multi-photo studio queue, text layers, overlays, and cutout fallback behavior.
- Share-sheet intake into the inbox and importing into packs.
- "Add to WhatsApp" for both WhatsApp and WhatsApp Business, including mini-pack "Add with copies"
  fallback.
- Spanish (default) and English UI after switching in Settings.

## Code guidelines

- Follow the existing package structure under `app/src/main/java/com/stickered/app/` and the
  official Kotlin code style (4-space indentation, trailing commas where the surrounding code uses
  them).
- Keep the app offline and privacy-first: do not add accounts, analytics, ads, cloud backends, or
  telemetry. On-device processing and the existing ML Kit integration are fine.
- Preserve the WhatsApp ContentProvider contract and validator limits in
  `provider/StickerContentProvider.kt` and `data/PackValidator.kt`; changes there should include a
  clear explanation and tests where practical.
- Avoid new dependencies unless they are necessary and clearly justified. Prefer AndroidX/Kotlin
  APIs already in the project.
- Keep `local.properties`, build outputs, APKs, and generated files out of commits.

### Translations (Argentine Spanish and English)

The UI is authored in English, with Argentine Spanish (`es-AR`) as the default. English is a
pass-through. Translations live in `app/src/main/java/com/stickered/app/ui/i18n/Strings.kt`:

- When adding or changing a visible string, add the matching entry to `esArTranslations` (or a
  dynamic rule in `esArRules` when the text includes numbers or names).
- Use `AppText`/`tr()` for UI copy. Pass `translate = false` for user-authored content such as pack
  names, sticker text, and file names.
- Add or update assertions in `app/src/test/java/com/stickered/app/ui/i18n/StringsTest.kt`.

## Reporting bugs and suggesting features

Open an issue with:

- What you expected to happen and what actually happened.
- Steps to reproduce, including whether the pack is static or animated.
- Device model, Android version, Stickered version (shown in Settings), and whether you tested with
  WhatsApp or WhatsApp Business.
- Relevant error text or a screenshot if it does not contain personal media.

Please do not attach private photos/videos or secrets. For security vulnerabilities, follow
[SECURITY.md](SECURITY.md) instead of opening a public issue.

## Pull requests

1. Keep changes focused; describe the problem and the approach in the PR.
2. Run the build, unit tests, and lint commands above before submitting.
3. Update README/CHANGELOG when behavior, setup, or user-facing features change.
4. Confirm you have the right to submit your contribution under the MIT License.
