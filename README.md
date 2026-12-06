# Lumina TV (`lumina-v2`)

**Current version:** `v2.6.1` (`versionCode = 22`)

Native Android TV shelf and media player for Stremio-compatible add-ons, built with Kotlin, Jetpack Compose for TV, Media3 ExoPlayer (`1.11.1`), OkHttp (`4.12.0`), Coil (`2.7.0`), and ZXing (`3.5.3`).

Lumina is a remote-first, bring-your-own-source TV app with local profiles, saved watch progress, hardware-aware stream ranking, and power-loss-resilient local storage. It does not include a torrent client—sources that only expose a torrent infoHash are shown as unavailable, and peer-to-peer add-ons require confirmation before install.

## Screenshots

| Home | Movie Details |
| :---: | :---: |
| ![Home](screenshots/01-home.png) | ![Movie Details](screenshots/02-details.png) |

| Series Details | Discover |
| :---: | :---: |
| ![Series Details](screenshots/03-series-details.png) | ![Discover](screenshots/04-discover.png) |

| Search | Settings |
| :---: | :---: |
| ![Search](screenshots/05-search.png) | ![Settings](screenshots/06-settings.png) |

---

## Key Features

### Design & TV Navigation
- **Obsidian Glass & Cinema Gold UI**: High-contrast 10-foot TV typography, focused glass cards, and a collapsible left navigation rail (`Home`, `Discover`, `Search`, `Library`, `Add-ons`, `Settings`, `Profile`).
- **5 OTT Card View Styles**: Switchable in **Settings → Appearance → Card view** (`Small Poster`, `Poster`, `Large Poster`, `Long Poster`, `Landscape 16:9`) across Home, Discover, Library, and Search.
- **Compact 2-Pane Settings**: Organized into `Appearance`, `Playback`, `Audio`, `Subtitles`, and `Library & About` with compact `32.dp` option pills.
- **Search Filters**: Filter search results live by **All**, **Movies**, or **TV Shows** with match counts alongside quick Paste and Clear actions.
- **Zero-Friction Startup**: Automatically seeds a default `Admin` profile with Cinemeta on fresh installs; optional 4-digit PIN and profile picker on launch.
- **Clean Details Screen**: Hero details with seasons, episodes, cast, director, related titles, and Watchlist toggle, with smooth `BringIntoViewSpec` scroll-back to the top hero (embedded YouTube trailers and custom named lists removed).

### Stream Discovery, Ranking & Autoplay
- **Progressive Stream Loading**: Streams appear live via `streamsFlow` as each add-on responds, while subtitle add-ons prefetch in the background.
- **Smart Smoothness Ranking**: Ranks streams for smooth 4K playback on fast fiber connections (4K HDR10/HDR10+ & DD+/AAC preferred; DV-only without HDR fallback, TrueHD/DTS-HD, uncached links, foreign-only releases, and CAM/TS demoted), with a single-row filter bar (`Add-on` dropdown, `4K / 1080p / 720p` quality chips, `Sort: Smooth / Quality / Light`, and a `Best` badge).
- **Hardware- & Speed-Aware Autoplay (Movies & TV)**: Optional **Settings → Playback → Autoplay best stream** (off by default). `DeviceProfileProbe` inspects the TV's physical resolution (`4K`/`1080p`), HDR10/Dolby Vision panel support, hardware HEVC/AV1 decoders, and live network throughput (`Wi-Fi`/`Ethernet`), showing a clean loading spinner while resolving the best stream.
- **In-Player Stream Switcher (`Sources`)**: A dedicated **Sources** button in the player dock opens live-ranked sources inside the player drawer and switches streams mid-playback at your exact current timestamp.

### Media Player & Sync
- **Single-Row Cinema HUD + Dropdown Options Drawer**: Uncluttered bottom transport dock with an "Ends at h:mm a" clock and a compact right-side glass drawer (`Audio`, `Subtitles`, `Sources`, `Playback`, `Episodes`) using TV-friendly collapsible dropdowns with D-pad focus restoration.
- **Screen Aspect Scaling**: Hardware `videoSurfaceView` scaling with `Fit`, `Fill (Stretch)`, `Zoom (1.15×)`, and `Cinema (1.33×)` to crop 2.39:1 letterbox black bars while keeping subtitles crisp and unscaled.
- **A/V Lip-Sync Stability & Live Trim**: Uses synchronous MediaCodec queueing and `USAGE_MEDIA` / `AUDIO_CONTENT_TYPE_MOVIE` attributes (preventing Realtek RTD1325 / Dolby MS12 audio drift), plus a persistent real-time **Audio Sync** control (`-500ms` to `+500ms` via `OffsetVideoRenderer`).
- **Subtitles**: Strictly avoids forced tracks, auto-selects non-forced tracks in your preferred language (with optional **Auto-switch stream if subtitle missing** for Autoplay), supports SDH filtering, text size, background styling, customizable **Vertical position** (`2%`–`16%`, default **5%** above bottom), and real-time **Subtitle Sync** (`OffsetTextRenderer`).
- **Fast Startup & Scrubbing**: Pooled HTTP/2 `OkHttpDataSource`, 500ms initial playback buffer, 30–45s RAM back-buffer for instant rewind, `CLOSEST_SYNC` seeking, 60fps debounced remote scrubbing, live **Stream Info** card, and automatic pause + progress save on `ON_PAUSE`/`ON_STOP`.

### Power-Loss-Proof Local Persistence
- **4-Layer Durability (`LuminaStore`)**:
  1. Serialized writes with hardware `fsync` (`FileOutputStream.fd.sync()`) before atomic rename.
  2. Rolling verified backup (`lumina-state.json.bak`, also `fsync`'d) preserved before overwriting the primary state file.
  3. Independent `SharedPreferences` mirror (`lumina_state_backup`, synchronous `commit()`) for critical user data (profiles, add-ons, settings, PINs, watchlist), skipped during 15-second playback progress ticks.
  4. Self-healing startup recovery (`primary` → `.bak` → `.tmp` → `SharedPreferences` mirror) that automatically repairs `lumina-state.json` after an unclean power cut.

### Performance & APK Optimization
- Eliminated D-pad scroll stutter (removed offscreen FBO top-edge fade and animated 24dp shadow elevation, isolated Home hero state, 280ms metadata focus debounce, GPU rail reveal without width relayout, `LazyColumn` in Library).
- Tuned Coil image pipeline (25% RAM cache, 120 MB disk cache, `RGB_565`, downsampling), cached parsed `InstalledAddon` manifests, OkHttp connection pooling + 16 MB cache, and pre-compiled `StreamFacts` regexes.
- R8 minification and resource shrinking enabled (release APK reduced from ~10.9 MB to ~3.3 MB), plus Gradle configuration and build caching in `gradle.properties`.

---

## Version History

| Version | `versionCode` | Highlights |
| --- | --- | --- |
| `v2.6.1` | 22 | Fixed Screen Aspect with real video surface scaling (`Fit / Fill / Zoom 1.15× / Cinema 1.33×`), added customizable Subtitle vertical position (default 5% above bottom) in Settings & Player Options, removed manual Skip Intro button. |
| `v2.6.0` | 21 | Fixed Movie Autoplay timeout, strict non-forced subtitle enforcement + automatic fallback stream switching when default subtitle is missing, redesigned Player Options Drawer with compact TV dropdowns, added Autoplay loading spinner overlay on Details, removed Save to a list, added All/Movies/TV Shows filter to Search, compacted Settings buttons & added Skip Intro duration setting. |
| `v2.5.3` | 20 | Demote foreign-language-only releases & wrong-language inline subtitles in Autoplay and in-player Sources. |
| `v2.5.2` | 19 | Non-forced default subtitle priority in Autoplay + in-player **Sources** button & live mid-playback stream switcher. |
| `v2.5.1` | 18 | Power-loss-proof `LuminaStore` persistence (`fsync`, rolling `.bak`, `SharedPreferences` mirror, self-healing recovery). |
| `v2.5.0` | 17 | `DeviceProfileProbe` + hardware/speed-aware **Autoplay best stream** setting (off by default). |
| `v2.4.1` | 16 | Realtek RTD1325 / Dolby MS12 A/V lip-sync fix + persistent real-time **Audio Sync** (`-500ms..+500ms`). |
| `v2.4.0` | 15 | 400 Mbps 4K-first smoothness stream ranking + `Sort: Smooth / Quality / Light` chip + `Best` badge. |
| `v2.1.0–2.3.2` | 10–14 | Progressive `streamsFlow`, fast startup + RAM back-buffer, 60fps scrub, live Stream Info, Skip intro (+85s), Subtitle Sync, non-forced subtitle auto-pick, Details scroll-back fix, Trailers removed. |
| `v2.0.0` | 9 | Obsidian Glass & Cinema Gold redesign, 2-pane Settings, single-row Player HUD + Glass Options Drawer. |
| `v1.1.0–1.3.0` | 2–8 | D-pad performance overhaul, Coil/OkHttp/manifest caching, auto-seeded `Admin` profile, 5 OTT Card view styles, R8 shrinking. |

---

## Build & Deploy

Requires **JDK 17** and the **Android SDK**.

```bash
cd Lumina
export JAVA_HOME="$(/usr/libexec/java_home -v 17 2>/dev/null || echo /opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home)"
./gradlew :app:testDebugUnitTest :app:assembleRelease && cp app/build/outputs/apk/release/app-release.apk dist/Lumina-tv.apk
```

The release APK is signed with the local debug key and copied to `dist/Lumina-tv.apk` (also at `app/build/outputs/apk/release/app-release.apk`).

### Sideload / Push to Android TV over ADB

```bash
adb connect <tv-ip>:5555

# Push to TV Downloads folder (for manual install)
adb -s <tv-ip>:5555 push dist/Lumina-tv.apk /sdcard/Download/Lumina-tv.apk

# Or install directly in place (preserves user data across versionCode bumps)
adb -s <tv-ip>:5555 install -r dist/Lumina-tv.apk
```
