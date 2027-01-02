<div align="center">

<img src="docs/icon.png" width="128" alt="Prism Icon" />

# Prism

**A modern, native Android Material You reimagining of the Lampa media ecosystem — built from the ground up for smartphones.**

[![Android CI](https://github.com/sh1zuku-svg/prism/actions/workflows/android-ci.yml/badge.svg)](https://github.com/sh1zuku-svg/prism/actions/workflows/android-ci.yml)
[![Release](https://img.shields.io/github/v/release/sh1zuku-svg/prism?color=f5b841&label=Release)](https://github.com/sh1zuku-svg/prism/releases/latest)
[![Prism Desktop](https://img.shields.io/badge/PC%20Version-Windows%20%7C%20Linux-0078D4?logo=windows&logoColor=white)](https://github.com/sh1zuku-svg/prism-desktop)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![MinSDK](https://img.shields.io/badge/Min%20SDK-24%20(Android%207.0)-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

<br />
<br />

<img src="docs/screenshots/mobile-showcase.png" width="100%" alt="Prism for Android — Material You Home, Media Details, Offline Downloads, and Media3 Cinema Player" />

</div>

---

## About Prism

**Prism** is a complete, ground-up **native Android** mobile reimplementation of **Lampa** (`lampa.mx`). Instead of wrapping a TV-oriented web interface inside an Android `WebView`, Prism is engineered natively in **Kotlin + Jetpack Compose + Material 3 (Material You)** specifically for ergonomic one-handed phone ergonomics, fluid 120Hz scrolling, hardware & FFmpeg media playback, and deep Android OS integration.

All core Lampa integrations — **TMDB**, **CUB**, **TorrServer**, **Jackett / Prowlarr**, and **Lampa JS plugins** — remain compatible and configurable natively.

> **Looking for the PC version?** **[Prism Desktop](https://github.com/sh1zuku-svg/prism-desktop)** is the official native desktop companion for **Windows 10/11** and **Linux** — featuring Phone ↔ PC **LAN Cast**, mobile **Remote Control**, and direct **Wi-Fi Sync**.

---

## Key Features

- **Material You & Adaptive Design**
  - Dynamic wallpaper color extraction (`dynamicDarkColorScheme` / `dynamicLightColorScheme` on Android 12+), curated dark/light/AMOLED themes, custom Prism adaptive & monochrome launcher icon, and a **Material You Home Screen Widget** (*Continue Watching*).
- **Full Catalog, Discovery & CUB Sync**
  - Home carousels (customizable row order), Movie / Series / Cartoon / Anime hubs, CUB collections, advanced multi-criteria filters, actor filmographies, episode calendars, watch history, timelines, notifications, achievements, and voice search.
- **Torrents, Parsers & TorrServer**
  - Built-in **Jackett**, **Prowlarr**, and **TorrServer** search with smart HTTPS/HTTP fallback, browser `User-Agent` bypass, 1-tap JacRed/Jackett presets (`jac-red.ru`, `jac.red`, `jacred.pro`, `jacred.viewbox.dev`), file selection sheets, viewed badges, and offline video downloads (`DownloadManager`).
- **Cinema-Grade Media3 Player + FFmpeg**
  - Bundled **Media3 ExoPlayer** + **FFmpeg audio decoder (`media3-ffmpeg-decoder`)** supporting **AC-3, E-AC-3, DTS, TrueHD, FLAC, Opus, AAC**.
  - Touch gestures (left brightness swipe, right volume swipe, horizontal seek scrub, double-tap `±N`s), screen lock, auto-landscape rotation, **Picture-in-Picture (PiP)**, `MediaSession`, next-episode countdown & in-player episode switcher, and live TorrServer peer/speed telemetry.
- **Extensions & Self-Updating**
  - Headless [`PluginBridge`](app/src/main/java/com/lampa/nativeapp/plugin/PluginBridge.kt) with OkHttp CORS proxy for Lampa JS plugins + searchable CUB Extensions Store.
  - Built-in **GitHub Releases auto-updater** with trilingual changelogs and persistent APK signing.
  - Parental PIN protection for Settings & Extensions, custom menu layout, and App Links (`lampa.mx`, `themoviedb.org`).

---

## Prism Desktop (PC Version — Windows & Linux)

Prefer watching on a big monitor or TV-connected PC? **[Prism Desktop](https://github.com/sh1zuku-svg/prism-desktop)** is the official cross-platform desktop client built with **C# / .NET 8**, **Avalonia UI**, and hardware-accelerated **`libmpv`**.

- **Cross-Platform Native Releases:**
  - **Windows 10 / 11:** Native Mica / Acrylic Fluent UI (`.exe` installer & portable `.zip`), Windows SMTC media keys, Microsoft Edge WebView2 for Lampa JS plugins, and Discord Rich Presence.
  - **Linux (X11 / Wayland / SteamOS):** OpenGL `libmpv` rendering with `.AppImage`, `.deb`, and `.tar.gz` packages plus Discord Rich Presence.
- **Seamless Phone ↔ PC Synergy:**
  - **LAN Cast to PC:** Auto-discover Prism Desktop over local Wi-Fi and send movies or torrent streams straight from your phone to your computer screen.
  - **Mobile Remote Control:** Use Prism Android as a live remote for the PC player (`Play/Pause`, seek, volume, episode switching, fullscreen, or stop).
  - **Direct Wi-Fi Sync:** Sync bookmarks, watch timelines, and app settings directly between Android and PC without intermediate accounts.
- **Feature Parity:** Embedded `TorrServer` + server profiles, Jackett/JacRed/Prowlarr, Smart Downloads, **AniSkip**, Night Mode DRC audio, Sleep Timer, **Trakt.tv**, **Shikimori**, and Watch Statistics in `English`, `Russian`, and `Ukrainian`.

> Download the latest PC builds in **[Prism Desktop Releases](https://github.com/sh1zuku-svg/prism-desktop/releases/latest)**.

---

## Tech Stack

| Layer | Technology |
| --- | --- |
| **Language** | Kotlin 2.0.21, Coroutines & Flow |
| **UI** | Jetpack Compose (BOM 2024.12.01), Material 3, Dynamic Color |
| **Playback** | AndroidX Media3 ExoPlayer 1.5.1 + Jellyfin `media3-ffmpeg-decoder` |
| **Networking** | OkHttp 4.12, `kotlinx.serialization` |
| **Persistence** | Room 2.6.1, Jetpack DataStore Preferences |
| **Images** | Coil 2.7 |
| **Widget** | Android `AppWidgetProvider` + `values-v31` Material You palette |

---

## Plugin Development

Prism includes a hybrid JS runtime ([`PluginBridge`](app/src/main/java/com/lampa/nativeapp/plugin/PluginBridge.kt)) that translates Lampa-compatible plugins into native Material 3 buttons, selection bottom sheets, dialogs, and Media3 playlists — with CORS-free `OkHttpClient` networking and persistent `Lampa.Storage`.

- Read the **[Plugin Developer Guide](docs/plugins-guide.md)** for supported APIs, lifecycle events, and limitations.
- Try or fork the **[Example Plugin (`prism-hello-plugin.js`)](docs/examples/prism-hello-plugin.js)**:
  ```
  https://raw.githubusercontent.com/sh1zuku-svg/prism/main/docs/examples/prism-hello-plugin.js
  ```

---

## Build From Source

```bash
git clone https://github.com/sh1zuku-svg/prism.git
cd prism
./gradlew testDebugUnitTest assembleDebug
```

The compiled APK will be located at `app/build/outputs/apk/debug/app-debug.apk`.
Pre-built APKs are published automatically in [GitHub Releases](https://github.com/sh1zuku-svg/prism/releases).

---

## О проекте (RU) / Про проєкт (UA)

- **RU:** **Prism** — это современное, полностью нативное переосмысление **Lampa** под смартфоны на Android (Kotlin, Jetpack Compose, Material You, Media3 + FFmpeg). В отличие от официальной веб-обёртки, приложение написано с нуля специально для мобильных экранов и поддерживает TMDB, CUB, TorrServer, Jackett/Prowlarr, JS-плагины, PiP, жесты плеера, офлайн-загрузки, виджет рабочего стола и автообновления с GitHub. Также доступна версия для ПК — **[Prism Desktop](https://github.com/sh1zuku-svg/prism-desktop)** (Windows 10/11 и Linux) с отправкой видео по LAN с телефона на компьютер, удалённым управлением плеером и Wi-Fi синхронизацией.
- **UA:** **Prism** — це сучасне, повністю нативне переосмислення **Lampa** для смартфонів на Android (Kotlin, Jetpack Compose, Material You, Media3 + FFmpeg). Додаток створений з нуля спеціально для мобільного користування та підтримує TMDB, CUB, TorrServer, Jackett/Prowlarr, JS-плагіни, PiP, жести плеєра, офлайн-завантаження, віджет робочого столу й автооновлення з GitHub. Також доступна версія для ПК — **[Prism Desktop](https://github.com/sh1zuku-svg/prism-desktop)** (Windows 10/11 та Linux) із відправленням відео по LAN зі смартфона на комп'ютер, віддаленим керуванням плеєром і Wi-Fi синхронізацією.
