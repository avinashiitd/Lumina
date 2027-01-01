# Changelog — Lumina (`app.lumina.tv` & `app.lumina.mobile`)

## Lumina Mobile v1.3.6 (`versionCode = 10`) — 2027-01-01

### Offline Downloads — Size Guard & Quality Controls (Mobile)
- **100 MB Minimum File-Size Check**: Filters out known `< 100 MB` streams, probes HTTP `Content-Length` (`HEAD` with `Range: bytes=0-0` fallback) before starting downloads, skips debrid placeholder/info clips automatically, and rejects any download whose response or finished file is under 100 MB.
- **Download Quality Picker (`4K`, `1080p`, `720p`)**: Offers available quality tiers with estimated file sizes when downloading movies, episodes, or seasons, plus an inline toggle to save the selection as the default for your current network.
- **Separate Wi-Fi & Mobile Data Defaults**: Added **Download quality (Wi-Fi)** and **Download quality (Mobile data)** (`Ask every time`, `4K`, `1080p`, `720p`) under **Settings › Playback**, with automatic fallback to the closest available tier when a title lacks the chosen resolution.

---

## Lumina TV v2.8.4 (`versionCode = 30`) & Lumina Mobile v1.3.5 (`versionCode = 9`) — 2027-01-01

### Discover — Sports & Dynamic Add-on Catalogs (TV & Mobile)
- **Automatic Sports Tab**: Detects installed sports add-ons and sports catalogs (live events, F1, cricket, football, UFC, NBA, NFL, PPV, and `Sports` genres inside Live TV add-ons) and surfaces a dedicated **Sports** chip alongside Movies and Series.
- **Sports Feed & Sport Pickers**: Adds a **Feed** switcher when multiple sports catalogs are present and a **Sport** filter picker when the catalog provides sport/genre options (handling both genre-required and genre-free catalogs cleanly).
- **Live TV & Custom Types**: Surfaces additional installed catalog types (e.g., **Live TV**, **Channels**, **Anime**) dynamically and refreshes Discover automatically whenever add-ons are installed, toggled, or reordered.
- **Sports Artwork Fallback**: Falls back to `background` artwork when a sports catalog item omits `poster`.

---

## Lumina TV v2.8.3 (`versionCode = 29`) — 2027-01-01

### UI Proportions & 10-Foot Ergonomics
- **Home**: Reduced featured hero copy height (`178dp → 160dp`) and top padding (`20dp → 14dp`) to bring more of the first shelf above the fold.
- **Details**: Reduced hero backdrop height (`312dp → 276dp`) and shrank cast/crew `PersonChip` sizing (`104dp → 92dp` width, `80dp → 68dp` avatar).
- **Cards & Focus**: Narrowed Continue Watching landscape cards (`296dp → 264dp`) and toned down card focus scale (`1.07× → 1.05×`) to reduce shelf crowding.
- **Player Overlay**: Upgraded `Up Next` action buttons from `small` to `compact` and increased options drawer dropdown touch/focus row heights (`40dp → 44dp` header, `34dp → 40dp` options with `BodySmall` typography).

### Navigation & Quick Actions
- **Continue Watching**: Added **Mark watched** action to `ContinueActionDialog` on both Home and Library.
- **Library Watchlist**: Added long-press (`Hold OK` / `Key.Menu`) support on `PosterCard` with a new `WatchlistActionDialog` (including key-repeat arming guard).
- **Details Actions**: Made the Details action row horizontally scrollable and added a dedicated **Sources** button when `Autoplay best stream` is enabled so you can still pick a stream manually.

---

## Lumina Mobile v1.3.4 (`versionCode = 8`) — 2027-01-01

### UI Proportions & Touch Ergonomics
- **Home**: Compacted `MobileHeroCard` height (`340dp → 232dp`), logo height (`46dp → 38dp`), inner padding (`Space.Md → Space.Sm`), and synopsis (`maxLines = 1`).
- **Details**: Reduced hero backdrop height (`276dp → 228dp`) and consolidated secondary actions into a 5-tile icon-above-label bar (`Watchlist`, `Watched`, `Download`, `Like`, `Hide`).
- **Download Controls**: Replaced text Download pills on Details episodes and Streams cards with `38dp` circular icon buttons (`CircleDownloadButton`).
- **Player Overlay**: Increased `BufferedSeekBar` touch target height (`32dp → 46dp`) and raised options drawer dropdown heights (`38dp → 44dp` header, `34dp → 42dp` option rows).

### Interaction & Playback
- **Pull-to-Refresh**: Added Material 3 `PullToRefreshBox` to both Home and Discover.
- **Search**: Wired `autofocus` (when query is empty) with keyboard activation and added an inline clear (`✕`) button to `TvField`.
- **Continue Watching (Offline-First)**: Updated `openContinue()` to check local completed downloads (`findByVideoId`) before falling back to the remote stream URL.

---

## Earlier Releases
- **Lumina TV `v2.6.2–2.8.2` (`versionCode = 23–28`)**: Earlier TV UI, playback, library, age-rating, and stability refinements leading up to `v2.8.2`.
- **Lumina TV `v2.6.1` (`versionCode = 22`)**: Fixed Screen Aspect with real video surface scaling (`Fit / Fill / Zoom 1.15× / Cinema 1.33×`), added customizable Subtitle vertical position (default 5% above bottom) in Settings & Player Options, and removed manual Skip Intro button.
- **Lumina Mobile `v1.0.0–1.3.3` (`versionCode = 1–7`)**: Initial touch-first Android smartphone release, offline downloads, and parity updates through `v1.3.3`.
