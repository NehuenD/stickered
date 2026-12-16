# Changelog

All notable changes to Stickered are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Changed

- Prepared the project for public open-source release under the MIT License: added LICENSE,
  CONTRIBUTING, CODE_OF_CONDUCT, SECURITY, CHANGELOG, editor/Git attributes, and GitHub CI/templates.
- Removed dead code, unused colors/imports, a stale tracked analysis report, and a redundant resource
  qualifier.
- Documented fresh-clone build setup without committing machine-specific paths.

## [1.5.1] - 2026-12-16

### Added

- Native Kotlin + Jetpack Compose WhatsApp sticker studio for static and animated packs (Android 8.0+,
  API 26+).
- Static editor with fit/zoom/crop/rotate/flip/trim, die-cut outline and shadow, multi-layer text,
  erase/restore brush, and AI cutout with bundled offline person-segmentation fallback.
- Multi-photo edit queue with Save & next, Skip, and auto-add with defaults.
- Animated sticker pipeline for videos and GIFs: trim up to 10 seconds, live motion preview, size
  estimate, adaptive encoding ladder under 500 KB, framing zoom/pan, and static image/text/emoji
  layers baked into every frame.
- Pure-JVM animated WebP muxer (`RIFF` `ANIM`/`ANMF`) using Android's still-image WebP encoder.
- Pack management with WhatsApp contract validation/doctor, sync awareness (`image_data_version`),
  pack duplication, rename, accent colors, tray icon selection, and reordering.
- WhatsApp and WhatsApp Business handoff through the ContentProvider contract and
  `ENABLE_STICKER_PACK` intent, launched via `startActivityForResult`.
- Mini-pack (1–2 stickers) direct send with an "Add with copies" fallback when WhatsApp rejects it.
- Durable share-sheet inbox with per-type destination packs and batch import.
- Argentine Spanish default UI, English switch in Settings, on-device persistence, light/dark/system
  themes, and adaptive launcher icon.

### Fixed

- Fixed WhatsApp importer launch by using the Activity Result API for `startActivityForResult`.
- Fixed image bounds decoding and improved multi-photo/animated preview handling.
