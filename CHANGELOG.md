# Changelog

All notable changes in **Prism** (formerly *Lampa Native*) are documented here and automatically rendered inside the app update dialog and GitHub Releases.

## [v1.1.0]
### English
- **Rebranded to Prism:** New project identity, faceted glass Prism app icon (adaptive + Material You monochrome + in-app badge), updated repository (`sh1zuku-svg/prism`), and dedicated **About Prism** info card explaining its roots as a ground-up native Material You reimagining of **Lampa** for smartphones.
- **Trilingual Release Notes:** Standardized multi-language changelogs (**English**, **Українська**, **Русский**) in GitHub Releases and in-app updater.
- **Seamless Upgrades:** Preserves package ID and persistent CI signing certificate so `v1.1.0` installs cleanly over `v1.0.4`/`v1.0.5`.

### Українська
- **Ребрендинг у Prism:** Нова назва, кришталева іконка Prism (адаптивна + Material You монохром + логотип у застосунку), оновлений репозиторій (`sh1zuku-svg/prism`) та розділ **«О проекте Prism»** з описом переосмислення Lampa під смартфони.
- **Тримовний ченджлог:** Опис оновлень на GitHub і в застосунку тепер публікується одразу трьома мовами (EN / UK / RU).
- **Безшовне оновлення:** Збережено ідентифікатор пакета й постійний ключ підпису — `v1.1.0` встановлюється поверх `v1.0.4`/`v1.0.5` без втрати даних.

### Русский
- **Ребрендинг в Prism:** Новое имя проекта, гранёная стеклянная иконка Prism (адаптивная + монохром Material You + логотип в интерфейсе), обновлённый репозиторий (`sh1zuku-svg/prism`) и карточка **«О проекте Prism»** с описанием нативного переосмысления Lampa для смартфонов.
- **Трёхъязычные релизы:** Списки изменений на GitHub Releases и во встроенном обновляторе теперь оформляются на трёх языках (English, Українська, Русский).
- **Обновление поверх:** Сохранён прежний идентификатор пакета и постоянная подпись CI — `v1.1.0` ставится прямо поверх `v1.0.4`/`v1.0.5`.

## [v1.0.5]
### English
- **Fixed Player Audio:** Bundled Jellyfin `media3-ffmpeg-decoder` (`libffmpegJNI.so`) to decode AC-3, E-AC-3, DTS, TrueHD, FLAC, and Opus tracks natively on phones; added codec/channel track picker labels and unsupported codec diagnostics.

### Українська
- **Виправлено звук у плеєрі:** Вбудовано FFmpeg-декодер (`media3-ffmpeg-decoder`) для доріжок AC-3, E-AC-3, DTS, TrueHD, FLAC та Opus, оновлено вибір аудіодоріжок з відображенням кодека і каналів.

### Русский
- **Исправлен звук в плеере:** Подключён программный FFmpeg-декодер (`media3-ffmpeg-decoder` с `libffmpegJNI.so`) для дорожек AC-3, E-AC-3, DTS, TrueHD, FLAC и Opus, улучшен выбор аудиодорожек (кодек, каналы, диагностика).

## [v1.0.4]
### Fixed & Added
- Fixed TopAppBar overlap beneath status bar across bottom navigation tabs.
- Fixed Jackett HTTP 403 (`jac.red` / `jac-red.ru`) with Chrome User-Agent, smart HTTPS inference, HTTP/HTTPS & `status:healthy -> all` fallback, plus 1-tap Jackett presets and parser test button.
- Configured persistent CI APK signing keystore, player touch gestures, PiP, auto-landscape, episode playlist & countdown, TorrServer telemetry, DownloadManager export, parental PIN, home/menu customization, voice search, in-app trailers, App Links, and Material You widget.

## [v1.0.3]
- Added automatic GitHub Releases update checker, formatted changelog modal, and in-app APK installer (`FileProvider` + `REQUEST_INSTALL_PACKAGES`).

## [v1.0.2]
- Custom adaptive & Material You monochrome launcher icon.

## [v1.0.1]
- Fixed IME text input garbling in Settings, safe `JsonNull` parsing across TMDB/CUB/TorrServer/parsers, navigation URI double-decoding, and `ExoPlayer` startup race.

## [v1.0.0]
- Initial open-source release.
