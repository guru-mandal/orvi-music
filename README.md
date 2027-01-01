<div align="center">

<img src="assets/icon.png" alt="Orvi Music App Icon" width="112" height="112" />

# Orvi Music

**Modern, Ad-Free Native Android Music Player with Material 3 Expressive, Liquid Glass UI, Bit-Perfect Audio & Synced Lyrics.**

[![Android](https://img.shields.io/badge/Android-7.0%2B_(API_24--37)-0A0A0C?style=for-the-badge&logo=android&logoColor=white)](https://github.com/guru-mandal/orvi-music/releases)
[![Package](https://img.shields.io/badge/Package-com.orvimusic.guru-1F2937?style=for-the-badge)](https://github.com/guru-mandal/orvi-music)
[![License](https://img.shields.io/badge/License-GPL--3.0-111827?style=for-the-badge)](LICENSE)

**[Releases](https://github.com/guru-mandal/orvi-music/releases) · [Report a Bug](https://github.com/guru-mandal/orvi-music/issues) · [Request Feature](https://github.com/guru-mandal/orvi-music/issues)**

</div>

---

## Overview

**Orvi Music** (`com.orvimusic.guru`) is a fast, native Android music streaming and local audio client built with **Material 3 Expressive** and **Liquid Glass** UI. It supports phone, Android Auto, Wear OS, and Android TV builds.

---

## Features

<table>
  <tr>
    <td width="50%" valign="top">

#### Playback
- Stream tracks and music videos with background playback
- Android Auto, Wear OS & lockscreen media controls
- Offline downloads & caching with embedded tags and `.lrc` lyrics
- Skip silence & sleep timer

</td>
    <td width="50%" valign="top">

#### Audio Engine
- Bit-Perfect USB DAC direct output
- 15-band Parametric Equalizer & AutoEQ headphone presets
- Smart Automix transitions & smooth crossfade
- ReplayGain / LUFS normalization
- Real-time tempo & pitch control

</td>
  </tr>
  <tr>
    <td width="50%" valign="top">

#### Lyrics & Discovery
- Word- and line-synchronized lyrics (LRCLIB & multiple providers)
- Lyrics romanization & multi-language translation
- Personalized quick picks, mood radios & genre discovery
- Search songs, albums, artists, videos & playlists

</td>
    <td width="50%" valign="top">

#### Interface & Library
- Material 3 Expressive & Liquid Glass refraction UI
- Dynamic Monet colors, Light / Dark / Pure Black (AMOLED) themes
- Interactive home screen widgets
- Full local & cloud playlist management
- Custom tag editing & cover art selection

</td>
  </tr>
</table>

---

## Upcoming Features

- **Orvi Music Jam (Listen Together):** Real-time WebSocket playback sync, shared host queue, live chat, and 24/7 radio rooms (server setup planned for a future release).

---

## Building from Source

### Prerequisites
- **JDK:** OpenJDK 17 or higher
- **Android SDK:** API Level 37 (`compileSdk = 37`) with CMake & Android NDK

### Build Commands

```bash
git clone https://github.com/guru-mandal/orvi-music.git
cd orvi-music

# Debug build (no signing key required)
./gradlew assembleDebug

# Release build (requires signing configuration)
./gradlew assembleRelease
```

### Release Signing

Release builds require a keystore configured via environment variables, Gradle properties (`-PNAME=value`), `local.properties`, or `.env`:
- `SIGNING_KEY` (base64-encoded keystore), or
- `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS`, and `RELEASE_KEY_PASSWORD`

Use `-PminSdk=24` for Android 7.0+ builds.

---

## License

Orvi Music is licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENSE](LICENSE) for full terms and [NOTICE.md](NOTICE.md) for modification and attribution details.

Orvi Music modifications (`com.orvimusic.guru`): Copyright (C) 2027 Guru Mandal. Modified on 2027-01-01. Existing copyright and third-party license notices are preserved inside their respective source and license files in compliance with GPL-3.0, MIT, and OFL requirements.
