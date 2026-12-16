# Stickered

Stickered is a free, ad-free Android app for making WhatsApp stickers from your photos, videos and
GIFs.

Create static or animated sticker packs, edit your images, and send them straight to WhatsApp. No
account is needed, and everything is processed on your phone.

The app is available in **Argentine Spanish by default**, with an English switch in Settings.

**Status:** Active · MIT licensed · Android 8.0+

---

## What you can do

### Static stickers
- Turn photos into stickers with crop, rotate, flip, zoom and trim controls.
- Remove the background with one tap, or clean it up with an erase/restore brush.
- Add a die-cut outline, shadow, and layered text.
- Edit several photos in a row with Save & next, Skip, or auto-add the rest.
- Add photos quickly as-is, or open each one in the full editor.

### Animated stickers
- Create animated stickers from videos and GIFs up to 10 seconds long.
- Preview the clip and see the estimated final size before saving.
- Frame, zoom and pan the video, then add text, emoji or image overlays.
- Encode below WhatsApp's 500 KB animated sticker limit.

### Packs and sharing
- Create packs of 3–30 static or animated stickers.
- Check your pack with the built-in Pack Doctor (sizes, dimensions, emojis, alt text, tray icon and
  sync status).
- Rename, duplicate, reorder, recolor and pick a tray icon for each pack.
- Share photos and videos into Stickered from Gallery, Chrome or other apps.
- Send packs to WhatsApp or WhatsApp Business. For 1–2 sticker packs, Stickered tries sending them
  as-is and offers "Add with copies" if WhatsApp rejects them.

> Keep Stickered installed so WhatsApp can keep using your sticker packs.

---

## Build and install

Requirements: JDK 17+ and Android SDK 36 (or Android Studio). From the project root:

```powershell
# Windows
.\gradlew.bat :app:assembleDebug

# macOS / Linux
./gradlew :app:assembleDebug
```

The debug APK is created at `app/build/outputs/apk/debug/app-debug.apk`. Install it on a connected
device with:

```powershell
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

See [CONTRIBUTING.md](CONTRIBUTING.md) for SDK setup, tests and lint commands.

---

## Contributing

Contributions are welcome under the project's [MIT License](LICENSE). Please read
[CONTRIBUTING.md](CONTRIBUTING.md) and follow the [Code of Conduct](CODE_OF_CONDUCT.md).

For security issues, see [SECURITY.md](SECURITY.md). Release history is in
[CHANGELOG.md](CHANGELOG.md).

## License

Stickered is released under the [MIT License](LICENSE).

Copyright (c) 2026 Stickered contributors.

Stickered is an independent project and is not affiliated with or endorsed by WhatsApp or Meta.
WhatsApp is a trademark of Meta Platforms, Inc.
