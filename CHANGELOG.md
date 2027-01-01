# Changelog

All notable changes in **Prism** (formerly *Lampa Native*) are documented here and automatically rendered inside the app update dialog and GitHub Releases.

## [v1.2.1]
### English
- **Instant Movie/Series Loading:** Fixed a regression in `v1.2.0` where opening a movie or series waited on external rating/CUB background requests (which hung for up to 25s when `rating.kinopoisk.ru` is blocked in regions like Ukraine). Cards now render immediately once TMDB data arrives, while reactions, comments, and external ratings load silently in the background with short 2.5s timeouts and automatic backoff.
- **Rebuilt Hybrid JS Plugin Runtime:** Switched `PluginBridge` from custom pseudo-DOM objects to real Chromium WebView DOM + `MutationObserver`, safe post-load evaluation (`JSONObject.quote` eliminating `SyntaxError` on `//` trailing comments and `</script>` strings), Chrome Mobile User-Agent headers, and 40+ `Lampa.*` APIs (`Storage.cache`, `Template.js`, `Utils.putScript`, `Base64`, `Arrays`, `Account`, `TMDB`, plus `Proxy` fallbacks).

### Українська
- **Миттєве відкриття фільмів і серіалів:** Виправлено затримку на екрані «Загрузка» з `v1.2.0` — тепер картка не чекає відповіді зовнішніх рейтингів (`rating.kinopoisk.ru`, який блокується без VPN в Україні) та коментарів CUB, а відкривається одразу після TMDB. Фонові рейтинги обмежені таймаутом 2.5 с з автоматичним захистом від повторних зависань.
- **Перероблено JS-рантайм плагінів:** Переведено рушій на реальний DOM WebView + `MutationObserver`, безпечне виконання скриптів після завантаження сторінки (виправлено синтаксичні помилки в мініфікованих плагінах) та додано понад 40 методів `Lampa.*` із захисним `Proxy`.

### Русский
- **Мгновенное открытие фильмов и сериалов:** Исправлено зависание на экране «Загрузка» из `v1.2.0` — карточка больше не ждёт завершения запросов к `rating.kinopoisk.ru` (который таймаутится по 25 секунд при блокировке, например, в Украине) и реакциям CUB, а открывается сразу после ответа TMDB. Для внешних рейтингов поставлен таймаут 2.5 сек и автоматический предохранитель.
- **Переделан JS-рантайм плагинов:** Движок переведён на реальный DOM WebView + `MutationObserver`, безопасное выполнение скриптов после `onPageFinished` (устранены `SyntaxError` из-за комментариев в конце минифицированных скриптов и тегов `</script>`), добавлены мобильный User-Agent и 40+ API `Lampa.*` с `Proxy`-подстраховкой от падений.

## [v1.2.0]
### English
- **Hybrid JS Extensions & Plugins Runtime:** Upgraded the embedded plugin engine (`PluginBridge`) with a jQuery-compatible DOM shim, CORS-bypassing OkHttp network proxy, persistent `Lampa.Storage`, and `Lampa.Select` / `Lampa.Modal` / `Lampa.Activity` / `Lampa.Player.playlist` integration — Lampa plugins now add working action buttons on movie pages, open native selection bottom sheets, and launch streams with playlists.
- **Native Kinopoisk & IMDb Ratings:** Added automatic IMDb and Kinopoisk score lookup (via Wikidata + `rating.kinopoisk.ru`) directly on card detail screens without needing third-party plugins.
- **144Hz & UI Performance Optimization:** Replaced heavy `SubcomposeAsyncImage` layouts with `AsyncImage` across all lists/grids, added global Coil memory (25%) + disk (128 MB) caching, shared single-decode `SettingsRepository` flows, marked data models `@Immutable`, enabled the display's maximum refresh rate mode (`preferredDisplayModeId`), and switched release builds to R8-optimized non-debuggable APKs (`assembleRelease`).

### Українська
- **Гібридний JS-рушій розширень і плагінів:** Оновлено `PluginBridge` з підтримкою jQuery/DOM-шиму, проксіюванням запитів через OkHttp (без CORS), постійним `Lampa.Storage` та інтеграцією `Lampa.Select` / `Lampa.Modal` / `Lampa.Activity` / `Lampa.Player.playlist` — кнопки плагінів тепер запускають нативні меню вибору озвучок/серій і плеєр із плейлистами.
- **Нативні рейтинги Кінопошуку та IMDb:** Додано автоматичне завантаження оцінок IMDb та КП (Wikidata + `rating.kinopoisk.ru`) безпосередньо в картці фільму/серіалу.
- **Оптимізація плавності та 144 Гц:** Замінено `SubcomposeAsyncImage` на `AsyncImage` у всіх списках і сітках, налаштовано кешування зображень Coil (25% RAM + 128 МБ диск), оптимізовано моделі (`@Immutable`) та потоки налаштувань, увімкнено максимальну частоту оновлення екрана й оптимізовані релізні збірки з R8 (`assembleRelease`).

### Русский
- **Гибридный JS-движок расширений и плагинов:** Прокачан `PluginBridge` — добавлен jQuery/DOM-шим, сетевой прокси через OkHttp (без CORS), сохранение `Lampa.Storage` и интеграция `Lampa.Select` / `Lampa.Modal` / `Lampa.Activity` / `Lampa.Player.playlist`. Кнопки плагинов на странице фильма теперь реально открывают нативные меню выбора, озвучки и плейлисты в плеере.
- **Нативные рейтинги Кинопоиска и IMDb:** Карточки фильмов и сериалов автоматически подтягивают оценки IMDb и КП (через Wikidata + `rating.kinopoisk.ru`).
- **Оптимизация плавности и 144 Гц:** Заменены тяжёлые `SubcomposeAsyncImage` на `AsyncImage` во всех каруселях и сетках, добавлен глобальный кэш Coil (25% RAM + 128 МБ диск), аннотация `@Immutable` на моделях, выбор максимальной герцовки дисплея (`preferredDisplayModeId`) и оптимизированные R8 релизные APK (`assembleRelease`).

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
