<div align="center">

<img src="assets/icon.png" alt="Orvi Music App Icon" width="112" height="112" />

# Orvi Music

**Ad-Free Open-Source Music, HD Music Video Reels & Dot-Matrix Audio Studio for Android**

[![Version](https://img.shields.io/badge/Version-v1.0.0-D71921?style=for-the-badge)](https://github.com/guru-mandal/orvi-music/releases/latest)
[![Android](https://img.shields.io/badge/Android-6.0%2B_(SDK_23--37)-0A0A0C?style=for-the-badge&logo=android&logoColor=white)](https://github.com/guru-mandal/orvi-music/releases/latest)
[![R8 Shrunk](https://img.shields.io/badge/APK-R8_%2B_ABI_Split-1F2937?style=for-the-badge)](https://github.com/guru-mandal/orvi-music/releases/latest)
[![License](https://img.shields.io/badge/License-GPL--3.0-111827?style=for-the-badge)](LICENSE)
[![Open Source](https://img.shields.io/badge/100%25-FOSS%20%26%20Ad--Free-10B981?style=for-the-badge)](README.md)

**[Official Website](https://guru-mandal.github.io/orvi-music/) · [Download APK (v1.0.0)](https://github.com/guru-mandal/orvi-music/releases/latest) · [Report a Bug](https://github.com/guru-mandal/orvi-music/issues) · [Request Feature](https://github.com/guru-mandal/orvi-music/issues)**

</div>

---

## Overview

**Orvi** (`com.orvi.music`) is a free, open-source, zero-tracker Android music & music-video player fusing **Nothing OS dot-matrix minimalism** with **Material 3 Expressive** dynamics and multi-platform catalog discovery.

Stream 320 kbps audio, switch seamlessly into **Full HD Music Video Reels** or **Fullscreen Landscape HD Video**, customize your entire studio theme & launcher icon, explore **Song DNA** backstories, and tune your sound in **Audio Lab 2.0** — completely ad-free.

---

## Screenshots

<table>
  <tr>
    <td align="center" width="25%"><b>Home Console</b><br><img src="assets/screenshots/home.jpg" width="190"/></td>
    <td align="center" width="25%"><b>Dot-Matrix Player</b><br><img src="assets/screenshots/player.jpg" width="190"/></td>
    <td align="center" width="25%"><b>1080p HD Video Reel</b><br><img src="assets/screenshots/reels.jpg" width="190"/></td>
    <td align="center" width="25%"><b>Synced Hindi Lyrics</b><br><img src="assets/screenshots/lyrics.jpg" width="190"/></td>
  </tr>
  <tr>
    <td align="center" width="25%"><b>Artist Profiles</b><br><img src="assets/screenshots/artist.jpg" width="190"/></td>
    <td align="center" width="25%"><b>Full-Bleed Backdrop</b><br><img src="assets/screenshots/player-backdrop.jpg" width="190"/></td>
    <td align="center" width="25%"><b>Library &amp; Stats</b><br><img src="assets/screenshots/library.jpg" width="190"/></td>
    <td align="center" width="25%"><b>Offline Vault &amp; MP3</b><br><img src="assets/screenshots/downloads.jpg" width="190"/></td>
  </tr>
  <tr>
    <td align="center" width="33%"><b>6 Vivid App Icons</b><br><img src="assets/screenshots/app-icons.jpg" width="190"/></td>
    <td align="center" width="33%"><b>Custom Theme Studio</b><br><img src="assets/screenshots/custom-theme.jpg" width="190"/></td>
    <td align="center" width="33%"><b>Music Settings</b><br><img src="assets/screenshots/settings.jpg" width="190"/></td>
  </tr>
</table>

---

## Key Features

### Streaming, Video & Discovery
- **Multi-Source Music Engine**: Unified search & discovery across YouTube Music / InnerTube, JioSaavn (320 kbps AAC), Apple Music RSS Charts, Spotify Editorial Playlists, Audius Indie, and Local Device Audio (`MP3 / M4A / FLAC`).
- **Short Reels (`MusicFlow`) & Fullscreen HD Video**:
  - Vertical swipeable Music Reels with crisp **Full Frame** / **Crop** toggle, bitrate lock (`1080p / 720p HD`), and real-time audio timestamp sync.
  - On-device **BotGuard WebView & HLS fallback** extractor so music videos play reliably even when mobile carrier IPs encounter `LOGIN_REQUIRED`.
  - Smooth handoff into **Fullscreen Landscape Video** (`MusicVideoActivity`) with PiP support, brightness/volume swipe gestures, and baked letterbox auto-crop.
- **Language-Strict Auto-Radio**: Pick your preferred languages on launch (Hindi, English, Punjabi, Tamil, Telugu, Bhojpuri, Marathi, Bengali); tapping a song from Search plays that track and auto-syncs similar artist & language-matched tracks into the queue.
- **Dedicated Artist Profiles (`ArtistProfileActivity`)**: Verified hero banners, follower stats, expandable Wikipedia + catalog bio, **Play All / Shuffle / Radio Mix**, Popular Tracks, Albums & Singles, Featured Playlists, and Similar Artists.

### Audio Lab 2.0 & Smart Playback
- **Real-Time Media3 DSP**: Built-in PCM16 **8D Spatial Stereo Stage Widener** (`StereoWidenerAudioProcessor`), 5-band hardware Equalizer presets (`Studio Flat`, `Deep Bass`, `Spatial HD`, `Vocal Clear`, `EDM Club`, `Late Night`), Sub-Bass Boost, Loudness Enhancer, and Vibe Presets (**Normal**, **Slowed + Chill**, **Nightcore**, **Crisp 1.05x**).
- **SponsorBlock Auto-Skip**: Automatically skips community-tagged non-music intros, outros, and off-topic talking segments on YouTube-sourced tracks.
- **Crossfade & Animated Sleep Timer**: Smooth crossfade transitions (`0s–8s`) and a live dot-matrix countdown ring sleep timer.
- **Offline Music Vault**: Background audio downloads with Wi-Fi-only guard, folder scan for local MP3/FLAC files, and local playlist manager (including **Save Queue as Playlist**).

### Lyrics, Song DNA & Stats
- **5-Provider Synchronized Lyrics**: Fetches timestamped & rich lyrics from **LRCLIB**, **SimpMusic Lyrics**, **BetterLyrics (TTML)**, **YouLyPlus**, and **JioSaavn** with multi-style display (`Spotify Bold`, `Typewriter Mono`, `Apple Float`, etc.) and distraction-free full-screen lyrics mode.
- **Song DNA**: Instant "Behind the Song" stories and artist biographies powered by the Wikipedia REST API & catalog metadata.
- **On-Device Listening Stats**: Tracks plays, total listening time, top artists, and most replayed tracks privately on-device.

### Customization & Aesthetics
- **6 Home UI Layouts**: Nothing OS, Apple Music, Spotify, JioSaavn, YouTube Music, and Material You styles.
- **Nothing Dark / Light + Custom Theme Studio**: Live dark/light switching, color accent swatches, custom background/accent theme creator, 8 animated bottom navigation styles, and **6 Vivid Color App Icons** (`Nothing Dark`, `Crimson Red`, `Nothing Light`, `Sapphire Blue`, `Neon Emerald`, `Royal Violet`).

---

## Download & Installation (Multi-ABI APKs)

Release APKs are compiled with **R8 full-mode shrinking + resource shrinking + ABI splitting** to keep downloads fast and lightweight:

| APK Variant | Best For | Architecture | Download |
| :--- | :--- | :--- | :--- |
| **`arm64-v8a`** *(Recommended)* | Modern Android phones (2018+) — **Smallest size** | 64-bit ARM | [Download from Releases](https://github.com/guru-mandal/orvi-music/releases/latest) |
| **`universal`** | Works on every Android phone & tablet | All ABIs | [Download from Releases](https://github.com/guru-mandal/orvi-music/releases/latest) |
| **`armeabi-v7a`** | Older 32-bit Android devices | 32-bit ARM | [Download from Releases](https://github.com/guru-mandal/orvi-music/releases/latest) |
| **`x86_64`** / **`x86`** | Android Emulators, ChromeOS & x86 tablets | x86 / 64-bit | [Download from Releases](https://github.com/guru-mandal/orvi-music/releases/latest) |

Or grab the one-click download from the **[Official Website](https://guru-mandal.github.io/orvi-music/#download)**.

---

## Build from Source

1. **Clone the repository**
   ```bash
   git clone https://github.com/guru-mandal/orvi-music.git
   cd orvi-music
   ```
2. **Configure Android SDK**
   ```bash
   cp local.properties.template local.properties
   # Edit local.properties and set sdk.dir=/path/to/your/android/sdk
   ```
3. **Build Shrunk Multi-ABI Release APKs**
   ```bash
   ./gradlew :app:assembleRelease
   ```
   Output APKs generated in `app/build/outputs/apk/release/`:
   - `app-arm64-v8a-release.apk`
   - `app-armeabi-v7a-release.apk`
   - `app-x86_64-release.apk`
   - `app-x86-release.apk`
   - `app-universal-release.apk`

> **Private Signed Releases**: Run `.\scripts\create-release-keystore.ps1` locally to generate a `.jks` keystore and `keystore.properties` (automatically ignored by `.gitignore`), or configure GitHub Actions secrets `KEYSTORE_BASE64`, `KEY_ALIAS`, `STORE_PASSWORD`, and `KEY_PASSWORD`. Never commit `.jks`, `.keystore`, `keystore.properties`, or `local.properties`.

---

## Open-Source Acknowledgements

Orvi builds cleanly with inspiration from great open-source projects:
- **[Echo Music](https://github.com/EchoMusicApp/Echo-Music)** — Song DNA, BetterLyrics/SimpMusic/YouLyPlus integrations, Media3 Stereo Widener DSP, and SponsorBlock architecture inspiration
- **[NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor)** — YouTube stream metadata & extractor toolkit
- **[AndroidX Media3](https://github.com/androidx/media)** — ExoPlayer, HLS/DASH, and PCM audio pipeline
- **[LRCLIB](https://lrclib.net/)**, **[Better Lyrics](https://better-lyrics.boidu.dev/)**, & **[SponsorBlock](https://sponsor.ajay.app/)**

---

## Legal Disclaimer & License

- Orvi is 100% free, open-source software licensed under the **[GNU General Public License v3.0](LICENSE)** with **no ads, trackers, or monetization**.
- Orvi does not host or distribute copyrighted media files; it acts strictly as a client accessing publicly available streams and metadata. Users are responsible for complying with local laws and platform Terms of Service.
- **Modification Notice (GPLv3):** Orvi is a modified and rebranded version originally derived from [DotMelo](https://github.com/adityasaini404/DotMelo) v1.0.0 (`Copyright (C) 2026 Aditya Saini and DotMelo Contributors`). Rebranding modifications were made on 2026-12-25. See [LICENSE](LICENSE) for the original license and copyright notice.
