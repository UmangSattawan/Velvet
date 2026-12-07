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

## What's New in v1.0.4

- **Redesigned Velvet Sculpted Expanding Dock** — A brand-new original bottom navigation dock featuring an architectural squircle Liquid Glass / Obsidian frame where the active tab smoothly expands into a luminous high-contrast concentric pill with Space Grotesk typography while inactive tabs stay ultra-clean icon-only controls.
- **Android 16 Live Updates & OEM Dynamic Island Support** — Standard Media3 `MediaSessionService` with `CATEGORY_APP_MUSIC`, Android 16 `POST_PROMOTED_NOTIFICATIONS` Live Updates metadata, and OEM media capsule hints for HyperOS, One UI Now Bar, and OriginOS 6.
- **Lean Storage & Cache Hygiene** — Caps Coil artwork disk cache to 10 MB and automatically prunes leftover Chromium/WebView temporary caches on startup while preserving your Google Sign-In session intact.
- **Built-In GitHub Releases Auto-Updater** — Automatically checks `UmangSattawan/Velvet` for newer releases on launch with a Liquid Glass update popup, direct APK download, and a manual **Check for Updates** button in Settings.

## Download

Get the latest **v1.0.4** release directly from **[GitHub Releases](https://github.com/UmangSattawan/Velvet/releases/latest)**:

- **Latest Version:** `v1.0.4` (~3.5 MB optimized APK)
- **Minimum OS:** Android 8.0 (API 26) or newer
- **Install:** Download the latest release APK from Releases and allow installation from your browser or file manager if prompted.

## Features

- **Velvet Sculpted Expanding Dock** — Bespoke floating squircle navigation bar with concentric expanding active pill, smooth spring physics, and seamless Liquid Glass / Obsidian Glass adaptation.
- **Toggleable Liquid Glass Interface** — True dark monochrome surfaces with real-time refractive floating navigation chrome, plus a live **Settings → Appearance** toggle to switch to Performance Obsidian Glass anytime.
- **120Hz / 144Hz Native Motion** — High-refresh-rate display unlocking, GPU-only spring navigation transitions, and zero-jank scrolling.
- **Full-Screen Landscape Study Mode** — Dedicated landscape study companion with live clock & date, glowing ambient album poster, auto-hiding Liquid Glass transport deck, and optional unboxed flowing synced lyrics.
- **Instant Home Discovery & Mood Filters** — Cold-start snapshot caching, personalized picks, dynamic recommendation carousels, mood chips, and native pull-to-refresh.
- **Instant Search & Autocomplete** — Live YouTube Music search suggestions, unified results (Top Result, Songs, Artists, Albums, Playlists), and local search history.
- **Library & Account Sync** — Access Liked Music, saved albums, playlists, and listening history when signed in with your Google account.
- **Now Playing & Synced Lyrics** — Ambient artwork stage, queue management, track audio inspection, and Apple Music-style line-synced / static lyrics.
- **Built-In GitHub Releases Updater** — Silent background release checks on launch with a Liquid Glass update dialog and direct APK download link.
- **YouTube Premium Audio Detection** — Automatically detects active YouTube Premium membership to unlock higher-bitrate audio streams (256 kbps+).
- **Background Playback (Media3)** — Gapless ExoPlayer playback, persistent queue restoration, lock-screen controls, and OEM Dynamic Island / Android 16 Live Updates media pill support.

## Tech Stack

- **UI:** Jetpack Compose, Material 3, [Backdrop](https://github.com/Kyant0/AndroidLiquidGlass) (Toggleable Liquid Glass)
- **Architecture:** Clean Multi-Module MVVM + Unidirectional StateFlow
- **DI & Async:** Dagger / Hilt, Kotlin Coroutines & Flow
- **Media & Networking:** AndroidX Media3 (ExoPlayer & MediaSession), Ktor, Coil 3, InnerTubeX
- **Persistence:** Room Database (queues & search history), AES-GCM Keystore `SessionVault`
- **Optimization:** R8 Full Mode, Resource Shrinking, ART Baseline Profile

## Project Structure

| Module | Responsibility |
| --- | --- |
| `:app` | Application entry point, navigation host, floating chrome, and DI bindings |
| `:core:auth` | Google sign-in WebView flow and AES-GCM encrypted local session vault |
| `:core:database` | Room database for search history and persisted playback queues |
| `:core:designsystem` | Monochrome Liquid Glass / Obsidian Glass components, appearance preferences, typography, shapes, spacing, and 144Hz motion tokens |
| `:core:share` | Share sheet and link generation for tracks, albums, artists, and playlists |
| `:core:ui` | Shared catalog cards, rows, carousels, and screen state views |
| `:data` | Repositories coordinating catalog, instant home cache, library, lyrics, and local storage |
| `:domain` | Pure Kotlin domain models, player state contracts, and repository interfaces |
| `:feature:home` | Home feed, mood filtering, and personalized recommendations |
| `:feature:search` | Search bar, autocomplete suggestions, results feed, and recent searches |
| `:feature:library` | Signed-in library collections, Liked Music, and listening history |
| `:feature:browse` | Artist, album, and playlist detail screens |
| `:feature:player` | Now Playing screen, Study Mode, queue sheet, track details, and lyrics stage |
| `:feature:settings` | Appearance toggle, Account & Premium status card, community links, About, and UPI support |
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
