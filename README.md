# Stickered

A native, offline, ad-free **WhatsApp sticker studio** for Android. Turn photos, videos and GIFs
into static or animated sticker packs and push them straight into WhatsApp.

Built with Kotlin + Jetpack Compose. No account, no cloud, no third-party analytics.

---

## What it does

### Packs
- Create static or animated packs (3–30 stickers, exactly like WhatsApp requires).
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
- Batch import up to 20 photos at once.

### Animated stickers
- Video or GIF → animated WebP, trimmed to 10 seconds.
- Adaptive ladder: **15 fps/q78 → 12/q64 → 10/q52 → 8/q42 → 8/q32 → 8/q24**, stopping under 500 KB.
- Filmstrip preview, range trim, fit/crop, margin, per-pass progress, final KB readout.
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

---

## Build

Requirements: JDK 17+, Android SDK 36, API 26+ device.

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

Install:

```powershell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The unit test suite round-trips real animated WebP frames through the muxer, then extracts the first
frame back out as a still image.

### Toolchain notes
- AGP 8.13.2 / Gradle 8.14.3 / Kotlin 2.5.0 / Compose BOM 2026.06.01 (the newest Compose line that
  still targets `compileSdk 36`).
- Dependency versions are pinned intentionally; newer androidx artifacts require AGP 9.1 + SDK 37.

---

## Known constraints / notes
- Animated WebP import is not supported (video/GIF only). Existing animated stickers can still be
  previewed and used as tray icons.
- GIF decoding uses Android's legacy `Movie` decoder; unusual disposal-method GIFs may show artifacts.
- ML Kit Subject Segmentation is an unbundled model (downloaded by Play services). If it is not
  available, Stickered falls back to the bundled offline person-segmentation model.
- Sticker sounds are reserved in the data model/provider columns but not exposed in the UI yet.
