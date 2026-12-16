# Stickered

A native, offline, ad-free **WhatsApp sticker studio** for Android. Turn photos, videos and GIFs
into static or animated sticker packs and push them straight into WhatsApp.

Built with Kotlin + Jetpack Compose. No account, no cloud, no third-party analytics.

The app ships in **Argentine Spanish by default**, with an English switch in Settings (the change is instant).

**Status:** Active · MIT licensed · Android 8.0+ (API 26+)

---

## What it does

### Packs
- Create static or animated packs (3–30 stickers, exactly like WhatsApp requires).
- **Single-sticker packs**: WhatsApp's published contract says 3–30, but current WhatsApp builds may
  accept 1–2. Stickered now lets you send the pack as-is; if WhatsApp rejects it, one tap offers
  “Add with copies” (duplicates the sticker to reach 3) and retries the handoff.
- Live **pack health / doctor** that re-implements WhatsApp's real validator: dimensions, byte caps,
  frame durations, tray icon, emoji and alt-text limits, identifier rules.
- **Re-sync awareness**: every add, delete, reorder, tray or alt-text change bumps
  `image_data_version`, and the UI tells you when WhatsApp has not seen the latest version.
- Duplicate, rename, accent-color, deploy-to-tray, tap-to-swap reorder.

### Static editor ("Studio")
- Fit-to-canvas with safe margin, zoom, crop-to-square, rotate, flip, transparent-edge trim.
- **One-tap AI cutout** (ML Kit Subject Segmentation, with bundled Selfie Segmentation fallback that
  works fully offline), plus erase/restore brush.
- **Die-cut outline** with width + color, optional offset shadow.
- Multi-layer text with fill, stroke, rotation, bold/italic/small-caps, drag-to-position.
- Live size budget meter; adaptive WebP quality search with a content-shrink fallback.
- **Multi-photo edit queue**: pick several photos, edit each in the studio, then Save & next,
  Skip, or Auto-add the rest with your defaults.

### Adding photos two ways
- **Quick add** converts selected photos as-is (memes, screenshots, finished art).
- **Edit photos one by one** opens the full studio for every selected photo, with a queue counter.
- Quick add can apply **automatic background removal** (toggle lives right in the add sheet).

### Animated stickers
- Video or GIF → animated WebP, trimmed to 10 seconds.
- Adaptive ladder: **15 fps/q78 → 12/q64 → 10/q52 → 8/q42 → 8/q32 → 8/q24**, stopping under 500 KB.
- **Live motion preview** of the selected trim plus an **estimated final size meter** before encoding.
- **Fill / zoom / pan** the video up to the full 512 canvas, then place **static layers on top**:
  images/stickers, text and emoji. Each layer can be dragged, resized, rotated and (images) faded;
  text has fill, stroke, weight and rotation. Layers are baked into **every** encoded frame.
- Fit/crop, margin, play/pause, per-pass progress, final KB readout.
- Pure-JVM **animated WebP muxer** (no NDK/FFmpeg): each frame comes from Android's still-image WebP
  encoder and is packed into a spec-correct RIFF `ANIM`/`ANMF` container.

### Share-sheet intake
- Share photos/videos from Gallery, Chrome or Reddit straight into Stickered.
- Durable inbox, per-type destination packs (photos → static, clips → animated), auto-created
  "Shared stickers" / "Shared motion" packs if needed.

---

## WhatsApp handoff

The app implements the official `WhatsApp/stickers` contract exactly:

- **Provider authority** `com.stickered.app.stickercontentprovider`
  (debug: `com.stickered.app.debug.stickercontentprovider`).
- Routes: `metadata`, `metadata/{pack}`, `stickers/{pack}`, `stickers_asset/{pack}/{file}`.
- Metadata columns: `sticker_pack_identifier`, `sticker_pack_name`, `sticker_pack_publisher`,
  `sticker_pack_icon`, `image_data_version`, `whatsapp_will_not_cache_stickers`,
  `animated_sticker_pack` (plus the optional link/email columns as nulls).
- Sticker columns: `sticker_file_name`, `sticker_emoji`, `sticker_accessibility_text`,
  `sticker_sound_file_name`.
- Intent: `com.whatsapp.intent.action.ENABLE_STICKER_PACK` with `sticker_pack_id`,
  `sticker_pack_authority`, `sticker_pack_name`; targets `com.whatsapp` and `com.whatsapp.w4b`,
  with a chooser when both are installed.
- Manifest declares the provider `exported`, `enabled`, `readPermission="com.whatsapp.sticker.READ"`,
  and a `<queries>` block for both WhatsApp packages.

Hard limits enforced before enabling "Add to WhatsApp":

| | Static | Animated | Tray |
|---|---|---|---|
| Canvas | 512×512 | 512×512 | 96×96 |
| Cap | 100 KB | 500 KB | 50 KB |
| Frames | 1 | ≥2, each ≥8 ms | 1 |
| Duration | — | ≤10 s | — |
| Emojis | 1–3 | 1–3 | — |
| Alt text | ≤125 chars | ≤255 chars | — |

> Keep Stickered installed. WhatsApp reads sticker bytes through Stickered's `ContentProvider`;
> uninstalling removes the packs from WhatsApp's tray.

---

## Project layout

```
app/src/main/java/com/stickered/app/
├── data/         models, packs.json store, repository, real WhatsApp validator, inbox
├── media/        EXIF loading, WebP inspector, still encoder, pure-JVM animated WebP muxer,
│                 video/GIF frame sources, adaptive animation pipeline
├── studio/       draft model, compositor, ML Kit cutout engine
├── provider/     StickerContentProvider (WhatsApp contract)
├── whatsapp/     intent + target discovery
├── ui/           AppViewModel, routes, theme, Home / Pack / Studio / Animated / Inbox / Settings
│   └── i18n/     Argentine Spanish + English strings and the AppText translator
└── MainActivity  Compose host + share-sheet intake
```

On-device layout:

```
/data/data/com.stickered.app/files/
├── packs.json
├── staging/
├── inbox/                      # shared media waiting to be imported
└── stickers/<pack_id>/{tray.webp,s_001.webp,...}
```

Writes go to `staging/`, are validated, then atomically moved into the pack folder; `packs.json`
is replaced atomically so the provider never serves a half-written pack.

Top-level project docs: [CONTRIBUTING.md](CONTRIBUTING.md), [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md),
[SECURITY.md](SECURITY.md), [CHANGELOG.md](CHANGELOG.md), and [LICENSE](LICENSE). GitHub Actions
runs the unit tests, debug build, and lint on pushes and pull requests.

---

## Build

Requirements: JDK 17+, Android SDK Platform 36 with Build-Tools 36.1.0, and an API 26+ device/emulator
for manual testing.

Gradle locates the Android SDK through the `ANDROID_HOME` / `ANDROID_SDK_ROOT` environment variable,
or through a local, untracked `local.properties` file:

```properties
# Windows (use forward slashes or escape backslashes)
sdk.dir=C:/Android/Sdk
# macOS / Linux
# sdk.dir=/opt/android-sdk
```

From the project root, use `gradlew.bat` on Windows or `./gradlew` on macOS/Linux:

```powershell
# Debug build
.\gradlew.bat :app:assembleDebug

# Unit tests
.\gradlew.bat :app:testDebugUnitTest

# Android lint
.\gradlew.bat :app:lintDebug

# Everything CI runs
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk` (application ID `com.stickered.app.debug`, so it can
be installed alongside a release build).

Install on a connected device:

```powershell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

For a minified release build run `.\gradlew.bat :app:assembleRelease`; it produces an unsigned APK at
`app/build/outputs/apk/release/app-release-unsigned.apk` that must be signed before distribution.

The unit test suite round-trips real animated WebP frames through the muxer, then extracts the first
frame back out as a still image, and checks the Argentine Spanish / English translator.

Never commit `local.properties`, APKs, keystores, or signing credentials. See
[CONTRIBUTING.md](CONTRIBUTING.md) for development and translation guidelines.

### Toolchain notes
- AGP 8.13.2 / Gradle 8.14.3 / Kotlin 2.5.0 / Compose BOM 2026.06.01 (the newest Compose line that
  still targets `compileSdk 36`).
- Dependency versions are pinned intentionally; newer androidx artifacts require AGP 9.1 + SDK 37.

---

## Known constraints / notes
- Argentine Spanish is the default; Settings → Idioma switches to English instantly and is persisted.
- WhatsApp's published minimum is 3 stickers, but current clients may accept 1–2. Stickered sends
  mini packs as-is and offers “Add with copies” as a fallback if WhatsApp rejects them.
- Animated WebP import is not supported (video/GIF only). Existing animated stickers can still be
  previewed and used as tray icons.
- Overlay images are placed as-is: images without transparency become a rectangular layer. Text/image
  layers are static and always render above the animation.
- GIF decoding uses Android's legacy `Movie` decoder; unusual disposal-method GIFs may show artifacts.
- ML Kit Subject Segmentation is an unbundled model (downloaded by Play services). If it is not
  available, Stickered falls back to the bundled offline person-segmentation model.
- Sticker sounds are reserved in the data model/provider columns but not exposed in the UI yet.

## Background removal roadmap
The current cutout path (Subject AI → bundled person fallback → erase/restore brush) is in place.
The next quality step is smarter object matting:

1. Use `SubjectSegmentation` multi-subject masks (`enableMultipleSubjects`) and let the user tap the
   subject(s) they want instead of always taking the whole foreground.
2. Refine the confidence mask with an edge-aware guided filter / feather pass, then do color
   decontamination on the 1–2 px halo so dark or green backgrounds don't bleed into the edge.
3. For solid backgrounds, add a corner flood-fill / color-key fallback before invoking a model.
4. For hair and fur, consider a small on-device alpha-matting model (MODNet/U2Net-style TFLite)
   behind the same "Remove background" button.
5. Cache masks per photo so the multi-photo queue can show a before/after toggle without rerunning inference.

---

## Contributing

Contributions are welcome under the project's [MIT License](LICENSE). Please read
[CONTRIBUTING.md](CONTRIBUTING.md) for setup, build/test/lint commands, translation guidelines, and
pull request expectations, and follow the [Code of Conduct](CODE_OF_CONDUCT.md).

To report a security issue, follow [SECURITY.md](SECURITY.md) instead of opening a public issue.
Release history is tracked in [CHANGELOG.md](CHANGELOG.md).

## License

Stickered is released under the [MIT License](LICENSE).

Copyright (c) 2026 Stickered contributors.

Stickered is an independent project and is not affiliated with or endorsed by WhatsApp or Meta.
WhatsApp is a trademark of Meta Platforms, Inc.
