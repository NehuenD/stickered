# Security Policy

## Supported versions

| Version | Supported |
|---|---|
| 1.5.x (latest) | Yes |
| Older versions | No |

## Reporting a vulnerability

Please **do not** open a public issue for security vulnerabilities.

Report the issue privately to the project maintainers through the repository hosting platform's
private vulnerability reporting / security advisory feature. If that is unavailable, contact a
maintainer privately before sharing details publicly.

Include as much of the following as you can:

- A description of the issue and its potential impact.
- Affected Stickered version (shown in Settings and in `app/build.gradle.kts`), Android version,
  device/emulator details, and whether the issue involves WhatsApp or WhatsApp Business.
- Reproduction steps or a proof of concept that does not contain personal media or secrets.
- Any suggested mitigation.

Maintainers will acknowledge reports on a best-effort basis and will coordinate disclosure with you
once a fix or mitigation is available. This is a volunteer open-source project; there is no bug
bounty program.

## Scope and security model

Stickered is a local, account-free Android app. It has no Stickered-operated backend, no analytics,
and no cloud storage. Relevant areas for security review include:

- The exported `StickerContentProvider` (`com.stickered.app.stickercontentprovider`, debug:
  `com.stickered.app.debug.stickercontentprovider`), its `com.whatsapp.sticker.READ` permission, and
  path/traversal handling for sticker assets.
- The WhatsApp handoff intent (`ENABLE_STICKER_PACK`) and whitelist provider query.
- Share-sheet intake (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`) handling of external URIs and media
  size limits.
- On-device file storage under the app's private data directory and atomic pack writes.
- Dependency and build-configuration issues in the Android project.

Sticker files, pack metadata, inbox media, and settings are stored in app-private storage. Debug
builds use the `com.stickered.app.debug` application ID. The ML Kit Subject Segmentation model is
managed by Google Play services on the device; Stickered does not send sticker content to a server.

Do not include real personal photos/videos, signing keys, or other sensitive data in reports. If you
believe a secret or private path was accidentally committed, report it privately so it can be removed
from the repository and, if needed, rotated.
