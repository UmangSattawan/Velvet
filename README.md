<p align="center">
  <img src="app/src/main/res/drawable/ic_velvet_logo.png" alt="Velvet app icon" width="108" height="108">
</p>

<h1 align="center">Velvet</h1>

<p align="center"><strong>Pure sound. Liquid glass.</strong></p>

<p align="center">
  An independent, open-source YouTube Music client for Android crafted natively with Kotlin, Jetpack Compose, and Media3.
</p>

<p align="center">
  <a href="https://github.com/UmangSattawan/Velvet/releases/latest">
    <img alt="Download Latest Release" src="https://img.shields.io/github/v/release/UmangSattawan/Velvet?label=Download%20Latest%20APK&style=for-the-badge&logo=android&logoColor=white&color=18181B&labelColor=09090B" />
  </a>
  <a href="https://t.me/+HaMHRr8n1844NmY1">
    <img alt="Telegram Channel" src="https://img.shields.io/badge/Telegram-Updates-18181B?style=for-the-badge&logo=telegram&logoColor=white" />
  </a>
</p>

<p align="center">
  <a href="https://developer.android.com"><img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?style=flat-square&logo=android&logoColor=white"></a>
  <a href="https://kotlinlang.org"><img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat-square&logo=kotlin&logoColor=white"></a>
  <a href="https://developer.android.com/compose"><img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white"></a>
  <a href="https://github.com/UmangSattawan/Velvet/releases"><img alt="GitHub Downloads" src="https://img.shields.io/github/downloads/UmangSattawan/Velvet/total?style=flat-square&label=Downloads&color=27272A"></a>
  <a href="LICENSE"><img alt="GPL-3.0" src="https://img.shields.io/badge/License-GPL--3.0-555555?style=flat-square"></a>
</p>

<p align="center">
  <a href="#screenshots">Screenshots</a> •
  <a href="#download">Download</a> •
  <a href="#features">Features</a> •
  <a href="#tech-stack">Tech Stack</a> •
  <a href="#project-structure">Architecture</a> •
  <a href="#building-from-source">Build</a> •
  <a href="#privacy--security">Privacy</a>
</p>

---

## Screenshots

<table align="center">
  <tr>
    <td align="center" width="25%">
      <img src="screenshots/home.jpg" alt="Velvet Home screen" width="210" />
      <br /><sub><strong>Home</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="screenshots/now_playing.jpg" alt="Velvet Now Playing screen" width="210" />
      <br /><sub><strong>Now Playing</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="screenshots/library.jpg" alt="Velvet Library screen" width="210" />
      <br /><sub><strong>Library</strong></sub>
    </td>
    <td align="center" width="25%">
      <img src="screenshots/settings.jpg" alt="Velvet Settings and Premium status" width="210" />
      <br /><sub><strong>Settings &amp; Account</strong></sub>
    </td>
  </tr>
  <tr>
    <td align="center" colspan="4">
      <img src="screenshots/study_mode.jpg" alt="Velvet Full-Screen Landscape Study Mode" width="860" />
      <br /><sub><strong>Study Mode (Full-Screen Landscape Clock, Ambient Artwork &amp; Synced Lyrics)</strong></sub>
    </td>
  </tr>
</table>

## What's New in v1.0.6

- **Custom App Icon Switcher** — Pick from 6 launcher icon styles (**Default**, **Cartoon DJ**, **Cyber**, **Kawaii**, **Shinobi**, and **Sorcerer**) right from Settings via `AppIconPickerDialog` and `AppIconManager`.
- **Upgraded Recommendation Engine & Mixes** — Refactored local recommendation pipeline with `VelvetRecommendationEngine` and `VelvetMixGenerator` for smarter Quick Picks, affinity queues, and home feed personalization.
- **Improved Search & Track Matching** — Introduced `VelvetSearchEngine` and `VelvetTrackMatcher` (with unit tests) for more accurate search ranking, cleaner result matching, and faster playback resolution.
- **Room Database v4 & Stream Mapping Cache** — Added `StreamMappingDao` and `RoomStreamMappingRepository` (Room schema `4.json`) to cache resolved stream mappings locally for faster repeat playback.
- **Notification Like Toggle & Sync** — Added heart outline/filled icons to media notifications with `TrackLikeSync` so you can like or unlike tracks directly from the notification shade.
- **Full Velvet Rebrand Cleanup & Ambient Polish** — Standardized core design tokens and components (`VelvetTokens`, `VelvetGooSwitch`, `VelvetElasticSlider`, `VelvetKaraokeView`, `VelvetSearchViewModel`), removed legacy festival-icon sync, and refined `HomeAmbientCanvas`.

## Download

Get the latest **v1.0.6** release directly from **[GitHub Releases](https://github.com/UmangSattawan/Velvet/releases/latest)**:

- **Latest Version:** `v1.0.6`
- **Minimum OS:** Android 8.0 (API 26) or newer
- **Install:** Download the latest release APK from Releases and allow installation from your browser or file manager if prompted.

## Features

- **4-Layer Personalized Discovery** — On-device listening graph (`song`, `artist`, `event`, `related_song_map`) driving **Quick Picks**, **Based on Your Last Listen**, **Speed Dial**, **Keep Listening**, **Forgotten Favorites**, **Similar Shelves**, and **Multi-Seed Affinity Radio Mixes**.
- **6-Provider 3-Tier Karaoke Lyrics & Romanization** — Word-by-word glow sweep, syllable-timed fill, sentence karaoke, persistent lyrics mode across track skips, and automatic phonetic romanization across 14+ non-Latin scripts.
- **VDS 2.2 Dynamic Glass Interface** — Real-time refractive floating chrome, always-on background blur behind every popup/dialog, metaball `VelvetGooSwitch` controls, pure-white elastic timeline slider, and zero-glitch instant mode when animations are disabled.
- **Velvet Sculpted Expanding Dock** — Bespoke floating squircle navigation bar with concentric expanding active pill, smooth spring physics, and seamless Liquid Glass / Obsidian Glass adaptation.
- **120Hz / 144Hz Native Motion** — High-refresh-rate display unlocking, GPU-only spring navigation transitions, and zero-jank scrolling.
- **Full-Screen Landscape Study Mode** — Dedicated landscape study companion with live clock & date, glowing ambient album poster, auto-hiding Liquid Glass transport deck, and optional unboxed flowing synced lyrics.
- **Parallel Token-Ranked Search & Autocomplete** — Simultaneous unfiltered + Songs-filtered YouTube Music search with token relevance scoring, live search suggestions, and local search history.
- **Library Structural Skeleton Loader & Account Sync** — Realistic shimmer skeleton mirroring Liked Music, Playlists/Albums carousels, circular Artist avatars, and Recently Played rows.
- **Custom App Icon Switcher** — Switch between 6 launcher icon styles (**Default**, **Cartoon DJ**, **Cyber**, **Kawaii**, **Shinobi**, **Sorcerer**) right from Settings.
- **Built-In GitHub Releases Updater** — Silent background release checks on launch with a blurred Liquid Glass update dialog and direct APK download link.
- **YouTube Premium Audio Detection** — Automatically detects active YouTube Premium membership to unlock higher-bitrate audio streams (256 kbps+).
- **Background Playback (Media3)** — Gapless ExoPlayer playback, persistent queue restoration, lock-screen controls, and OEM Dynamic Island / Android 16 Live Updates media pill support.

## Tech Stack

- **UI & Color Science:** Jetpack Compose, Material 3, `androidx.graphics:graphics-shapes`, AndroidX Palette, Google Material Color Utilities (`Hct`, `QuantizerCelebi`), [Backdrop](https://github.com/Kyant0/AndroidLiquidGlass)
- **Architecture:** Clean Multi-Module MVVM + Unidirectional StateFlow
- **DI & Async:** Dagger / Hilt, Kotlin Coroutines & Flow
- **Media, Lyrics & Transliteration:** AndroidX Media3 (ExoPlayer & MediaSession), ICU `Transliterator`, Kuromoji (`kuromoji-ipadic`) for Japanese Kanji-to-Romaji
- **Networking:** Ktor, OkHttp 4, Coil 3, InnerTubeX
- **Persistence:** Room Database v4 (`song`, `artist`, `song_artist_map`, `event`, `related_song_map`, `queues`, `search_history`, `stream_mappings`), AES-GCM Keystore `SessionVault`
- **Optimization:** R8 Full Mode, Resource Shrinking, ART Baseline Profile

## Project Structure

| Module | Responsibility |
| --- | --- |
| `:app` | Application entry point, navigation host, floating chrome, update popup, and DI bindings |
| `:core:auth` | Google sign-in WebView flow and AES-GCM encrypted local session vault |
| `:core:database` | Room v4 database for 4-layer recommendation telemetry, related-song graph, stream mappings, search history, and persisted playback queues |
| `:core:designsystem` | VDS 2.2 Liquid Glass / Obsidian Glass components, custom app icon switcher, goo switches, elastic slider, and 144Hz motion tokens |
| `:core:share` | Frosted share sheet and high-res card/link generation for tracks, albums, artists, and playlists |
| `:core:ui` | Shared catalog cards, rows, carousels, and screen state views |
| `:data` | 4-layer recommendation engine, 6-provider lyrics orchestrator, romanizer, and repositories |
| `:domain` | Pure Kotlin domain models, player state contracts, and repository interfaces |
| `:feature:home` | Personalized 4-layer Home feed, Quick Picks, mood filtering, and endless pagination |
| `:feature:search` | Parallel token-ranked search, autocomplete suggestions, results feed, and recent searches |
| `:feature:library` | Signed-in library collections, Liked Music, listening history, and structural skeleton loader |
| `:feature:browse` | Artist, album, and playlist detail screens |
| `:feature:player` | Now Playing screen, 3-Tier Karaoke lyrics, Study Mode, queue sheet, and track details |
| `:feature:settings` | VDS 2.2 appearance & discovery preferences, Account & Premium status card, community links, About, and UPI support |
| `:playback` | Media3 `MediaSessionService`, stream resolution, and media notifications |
| `:provider:api` | Provider-agnostic streaming, catalog, lyrics, and session interfaces |
| `:provider:youtube` | YouTube Music InnerTube client implementation and stream parsers |
| `:provider:botguard` | WebView-based BotGuard proof-of-origin attestation |
| `:build-logic` | Shared Android and Kotlin Gradle convention plugins |

## Building from Source

### Prerequisites

- **Android Studio** (Ladybug or newer recommended)
- **JDK 17**
- **Android SDK** (`compileSdk 37`, `minSdk 26`, `targetSdk 36`)

### Build & Test Commands

```bash
git clone https://github.com/UmangSattawan/Velvet.git
cd Velvet

# Build optimized release APK (~3.7 MB)
./gradlew :app:assembleRelease

# Build debug APK
./gradlew :app:assembleDebug

# Run domain and provider unit tests
./gradlew :domain:test :provider:youtube:test
```

The release APK is generated at `app/build/outputs/apk/release/app-release.apk`.

## Privacy & Security

- Velvet connects directly to YouTube Music and its media hosts with zero analytics, ads, or third-party trackers.
- Sign-in runs inside Google's official page; Velvet never sees or stores your Google password.
- Session tokens remain encrypted locally on-device using AES-GCM (`SessionVault`) and are wiped when you sign out.
- See [SECURITY.md](SECURITY.md) to report a security vulnerability.

## Community & Support

- **Updates & Releases:** [Telegram Channel](https://t.me/+HaMHRr8n1844NmY1)
- **Bug Reports & Feedback:** [GitHub Issues](https://github.com/UmangSattawan/Velvet/issues)
- **Creator:** [Umang Sattawan](https://github.com/UmangSattawan)

## Disclaimer & License

Velvet is an independent, unofficial client and is not affiliated with, endorsed by, or sponsored by YouTube or Google LLC.

Licensed under the [GNU General Public License v3.0](LICENSE). Third-party open-source attributions are listed in [NOTICE](NOTICE).

---

<p align="center">Copyright © 2026 Umang Sattawan</p>
