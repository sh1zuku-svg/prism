# Prism Android TV Roadmap (Multi-Module Architecture)

To support **Android TV** without duplicating core networking, parsers, database, Media3 playback, or Lampa plugin infrastructure — and without destabilizing the stable mobile releases on `main` — all Android TV architecture changes and tests are developed on the **`beta`** branch following this 5-stage multi-module plan.

> **Key Rule:** `:core` uses Gradle namespace `com.lampa.nativeapp.core` for build metadata/resources, while Kotlin packages inside `:core` intentionally stay under `com.lampa.nativeapp.*` (`data`, `player`, `plugin`, `ui.i18n`, `AppContainer`) so `:app` and `:tv` share code with minimal churn.

---

## Stage 1 — Extract `:core` Shared Library Module
- [x] Create `:core` Android Library module (`com.android.library`, Compose compiler enabled for `@Immutable` models & `PrismStrings`, KSP Room compiler, `consumer-rules.pro` for R8/ProGuard).
- [x] Move UI-agnostic layers from `:app` to `:core`:
  - `data/` (`local`, `model`, `remote`, `repository`)
  - `player/` (`CleanGainAudioProcessor`, `SubtitleSyncHelper`)
  - `plugin/` (`PluginBridge`)
  - `ui/i18n/` (`PrismStrings`)
  - `AppContainer`, `PlaybackEpisodeItem`, `PlaybackQueueContext`
  - Unit tests (`core/src/test/...`)
- [x] Decouple `:core` from `:app`-only Android components via clean parameters/callbacks:
  - `AppUpdater`: accept `currentVersionName` & `assetPrefix` instead of `BuildConfig`
  - `PrismDownloadManager`: accept `notificationSmallIconRes` & `onEnsureForegroundService` instead of `R` / `PrismDownloadForegroundService`
  - `AppContainer`: accept `onHistoryUpdated` callback instead of referencing `LampaContinueWidgetProvider`
- [x] Wire `:app` to `implementation(project(":core"))` and verify unit tests & APK build.

## Stage 2 — Extract Shared Screen State & Player Controller into `:core`
- [x] Extract ExoPlayer / Media3 setup (`PrismExoPlayerFactory`, `PrismPlayerHelpers`, `PrismPlaybackTracker`) with `CleanGainAudioProcessor`, tracks, subtitles, AniSkip, Night DRC, Smart Downloads, and Trakt/Shikimori scrobbling into `:core`.
- [x] Extract shared state & filtering logic (`TorrentFilterEngine`, `HomeFeedController`, `MediaDetailLoader`, `GlobalSearchController`) into `:core` and migrate mobile screens to consume them cleanly.

## Stage 3 — Create `:tv` Module (Compose for TV & D-Pad Navigation)
- [ ] Add `androidx.tv:tv-material` to `gradle/libs.versions.toml` and register `:tv` (`com.lampa.nativeapp.tv`) in `settings.gradle.kts`.
- [ ] Configure `tv/src/main/AndroidManifest.xml` with `android.software.leanback` (`required="true"`), `touchscreen` (`required="false"`), TV launcher banner (`320x180`), and `LEANBACK_LAUNCHER`.
- [ ] Build D-Pad-first screens: left `NavigationDrawer`, Hero Backdrop home carousels, focus-highlighted cards, and remote-friendly movie details + torrent picker.

## Stage 4 — TV-Specific Features & Phone ↔ TV Synergy
- [ ] TV Player OSD (`DPAD_LEFT/RIGHT` scrub preview, `OK`/`PlayPause`, `Down`/menu sheet, external player handoff to Vimu/Kodi/Nova/MX).
- [ ] Auto Frame Rate (**AFR**) via `Display.Mode` / `Surface.setFrameRate` and **HDMI Audio Passthrough** toggle (`AC-3` / `E-AC-3` / `DTS`).
- [ ] Embedded **LAN Receiver / Remote Server** (port `8195`: `/ping`, `/play`, `/status`, `/remote`, `/sync/export`, `/sync/import`) so Prism Android acts as a remote control, keyboard input, and Wi-Fi sync peer for Prism TV (matching Prism Desktop).
- [ ] Voice search (Google Assistant) & Android TV Home Channels (*Continue Watching* via `TvContractCompat` hooked to `AppContainer.onHistoryUpdated`).

## Stage 5 — Dual-APK GitHub Actions CI & Releases
- [ ] Update `.github/workflows/android-ci.yml` to build & sign both `:app:assembleRelease` (`prism-v*.apk` / `prism-mobile-v*.apk`) and `:tv:assembleRelease` (`prism-tv-v*.apk`).
- [ ] Configure `AppUpdater` (`assetPrefix = "prism-tv-"` on `:tv` vs `"prism-"` on `:app`) so in-app self-updates pick the right APK per device form factor.
