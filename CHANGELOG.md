# Changelog

All notable changes in **Prism** (formerly *Lampa Native*) are documented here and automatically rendered inside the app update dialog and GitHub Releases.

## [v1.6.0]
### English
- **Cinema Player Pro Upgrades:** Added **Sleep Timer** (15/30/45/60 min or end of episode), **Night Mode Sound (DRC)** in [`CleanGainAudioProcessor`](app/src/main/java/com/lampa/nativeapp/player/CleanGainAudioProcessor.kt) to boost quiet dialogue and tame loud explosions, **Subtitle Sync (`-0.5s .. +0.5s`)**, customizable subtitle color & bottom offset, configurable intro-skip duration, **AniSkip** OP/ED auto-detection via Shikimori, and **MediaSession notification shade & lock-screen controls**.
- **PC Remote Control, Wi-Fi Handoff Sync & Smart TV DLNA:** Upgraded Cast into a unified device hub supporting **Prism Desktop Wi-Fi Remote Control**, **bidirectional Wi-Fi backup sync** (bookmarks, timelines, plugins, search history), and direct **Smart TV UPnP/DLNA** SSDP casting.
- **Foreground Download Service, Smart Downloads & Torrent Filters:** Added a `dataSync` Android **Foreground Service** to prevent OEM battery savers from killing active downloads, **Smart Downloads** (auto-downloads next episode on Wi-Fi), **Hide CAMRip/TS** toggle, language chips, preferred studio highlighting (`★`), and default sort preferences.
- **Trakt.tv, Shikimori, TorrServer Profiles, Watch Stats & Shortcuts:** Added Trakt.tv Device Code login / watchlist import / auto-scrobble, Shikimori anime ratings & episode tracking, multi-profile **TorrServer** switcher (`Home / VPS`), cross-platform Android ↔ Desktop JSON backups, **Watch Statistics** summary card, and launcher **App Shortcuts** (`Search`, `Downloads`, `Bookmarks`, `History`).

### Українська
- **Оновлений плеєр:** Додано **таймер сну** (`15/30/45/60 хв` або в кінці серії), **нічний режим звуку (DRC)** для вирівнювання тихих діалогів і гучних сцен, **синхронізацію субтитрів (`-0.5s .. +0.5s`)**, колір і відступ субтитрів, налаштування кроку пропуску заставки, **AniSkip** для аніме (через Shikimori) та **медіа-керування у шторці й на екрані блокування**.
- **Пульт ПК, Wi-Fi Sync і Smart TV DLNA:** Єдине меню трансляції для відправки потоку та керування **Prism Desktop** як пультом, **двосторонньої синхронізації через Wi-Fi** (закладки, таймкоди, плагіни, історія) та трансляції на **Smart TV через DLNA/UPnP**.
- **Foreground Service, Smart Downloads і фільтри торентів:** Винесено активні завантаження у системний **Foreground Service** (MIUI/HyperOS/OneUI більше не переривають завантаження), додано **Smart Downloads** (автозавантаження наступної серії по Wi-Fi), фільтр «Без CAMRip», мови, виділення улюблених озвучок (`★`) і сортування за замовчуванням.
- **Trakt.tv, Shikimori, профілі TorrServer, статистика та ярлики:** Вхід у Trakt.tv (імпорт Watchlist і автоскробблінг), рейтинги та відмітка серій на Shikimori, перемикач **профілів TorrServer** (`Дім / VPS`), кросплатформні JSON-бекапи Android ↔ Desktop, **статистика переглядів** і швидкі **ярлики запуску**.

### Русский
- **Прокачка плеера:** Добавлен **таймер сна** (`15/30/45/60 мин` или в конце серии), **ночной режим звука (DRC)** в `CleanGainAudioProcessor` (выравнивание тихой речи и громких сцен), **синхронизация субтитров (`-0.5s .. +0.5s`)**, настройка цвета и отступа субтитров, настраиваемый шаг пропуска заставки, **AniSkip** для аниме (OP/ED через Shikimori) и **медиа-уведомление в шторке и на экране блокировки**.
- **Пульт ПК, Wi-Fi Sync и Smart TV DLNA:** Единое окно отправки потока с полноценным **пультом управления Prism Desktop**, **двусторонней синхронизацией закладок/таймкодов по Wi-Fi (Handoff)** и прямой трансляцией на **Smart TV по DLNA / UPnP**.
- **Foreground Service, Smart Downloads и фильтры торрентов:** Активные закачки теперь работают через системный Android **Foreground Service** (прошивки вроде MIUI/HyperOS/OneUI не обрывают скачивание в фоне), добавлен режим **Smart Downloads** (автоскачивание следующей серии по Wi-Fi), фильтр **Без CAMRip**, фильтры языков, подсветка любимых озвучек (`★`) и сортировка по умолчанию.
- **Trakt.tv, Shikimori, профили TorrServer, статистика и ярлыки:** Поддержка Trakt.tv (код входа, импорт Watchlist, автоскробблинг), рейтинги и отметка серий Shikimori, **профили TorrServer** (`Дом / VPS`), единый формат JSON-бэкапов Android ↔ Desktop, **статистика просмотров** и быстрые **App Shortcuts** на иконке приложения.

## [v1.5.1]
### English
- **Send to PC Button Fixed in Player & Added to Movie Details:** Restored the missing **Send to PC** (`Computer`) icon in the player's top bar with horizontal scrolling so icons never clip on narrow screens, and added a dedicated **На ПК** button on movie/series detail pages.

### Українська
- **Кнопка «Надіслати на ПК» у плеєрі та на сторінці фільму:** Повернуто іконку комп'ютера у верхню панель плеєра з горизонтальною прокруткою та додано кнопку **На ПК** на сторінку деталей фільму/серіалу.

### Русский
- **Кнопка «Отправить на ПК» в плеере и на странице деталей фильма:** Исправлена кнопка компьютера в верхней панели плеера (плюс горизонтальная прокрутка панели, чтобы иконки не обрезались на узких экранах) и добавлена кнопка **На ПК** на страницу деталей фильма/сериала.

## [v1.5.0]
### English
- **Play on PC (Wi-Fi LAN Cast):** Added automatic local network discovery (`LanCastClient`) and an **Отправить на ПК** button in the player top bar to hand off any stream directly to **Prism Desktop** on the same Wi-Fi (or via manual IP).
- **Online Subtitle Search:** Added **Найти субтитры онлайн** inside the player's Subtitles dialog to search and load `.srt`/`.vtt` subtitles by TMDB ID & episode without leaving the player.
- **Downloads Cleanup:** Added a one-tap **Удалить просмотренные** action in the Downloads Manager menu to automatically remove completed downloads already watched (>= 90%).

### Українська
- **Надіслати на ПК (Wi-Fi LAN Cast):** Додано автопошук **Prism Desktop** у локальній мережі та кнопку в плеєрі для миттєвої передачі потоку на комп'ютер.
- **Онлайн-пошук субтитрів:** Нова кнопка у діалозі субтитрів для пошуку та завантаження `.srt`/`.vtt` за TMDB ID прямо під час перегляду.
- **Очищення завантажень:** Додано пункт «Удалить просмотренные» у меню менеджера завантажень (видаляє завершені файли з прогресом >= 90%).

### Русский
- **Отправка видео на ПК (Wi-Fi LAN Cast):** Добавлен автопоиск **Prism Desktop** в локальной сети (и ручной ввод IP) с кнопкой в верхней панели плеера для мгновенного переноса просмотра с телефона на компьютер.
- **Поиск субтитров онлайн:** В меню субтитров плеера появилась кнопка **Найти субтитры онлайн** — поиск и загрузка `.srt`/`.vtt` по TMDB ID и номеру серии прямо во время просмотра.
- **Очистка просмотренных загрузок:** В меню менеджера загрузок добавлен пункт **Удалить просмотренные** для быстрого удаления завершённых фильмов и серий с прогрессом >= 90%.

## [v1.4.0]
### English
- **Full Resumable Download Manager:** Built a persistent Room-backed download queue (`PrismDownloadManager`) with HTTP `Range` pause/resume, HLS `.m3u8` VOD segment downloading (including AES-128), live speed & ETA, `All / Active / Completed / Failed` filter tabs, Pause All / Resume All, Wi-Fi-only toggle, storage usage meter, external player / share support, and one-tap export to public `Downloads/Prism`.
- **Download from Movie & Series Cards with Source Picker:** Added a dedicated **Download** button on every movie/series detail page, a **Download season** button, and per-episode download/offline-play icons. Pick your source from tracker search (with quality chips & batch multi-file checkboxes), existing **TorrServer** torrents, or **Online Plugins** (capturing plugin stream/playlist choices directly into the download queue).
- **Audio Boost Fix (No More "Tin Can" Sound):** Replaced Android's `LoudnessEnhancer` DRC compressor with a custom transparent ExoPlayer PCM `CleanGainAudioProcessor` (`0 / +3 / +6 / +9 / +12 dB`) with a smooth soft-knee peak limiter and bit-exact pass-through when Off.
- **Brightness & Player Lifecycle Fixes:** Restores window brightness (`BRIGHTNESS_OVERRIDE_NONE`) immediately upon exiting the player, switching to PiP, or backgrounding; reads actual system brightness before dragging; prevents overlapping PiP audio when launching an external player or casting; fixes stale timeline saving across episode switches; and clears temporary queues on player exit.

### Українська
- **Повноцінний менеджер завантажень:** Створено власну чергу завантажень на Room (`PrismDownloadManager`) із паузою/продовженням (`HTTP Range`), підтримкою HLS `.m3u8` потоків (включно з AES-128), живою швидкістю й ETA, фільтрами (`Усі / Активні / Готові / Помилки`), кнопками «Пауза всі» / «Продовжити всі», перемикачем «Тільки Wi-Fi», контролем пам'яті, відкриттям у зовнішніх плеєрах та експортом у публічну папку `Downloads/Prism`.
- **Кнопка «Завантажити» на картках і вибір джерела:** На сторінках фільмів, серіалів, сезонів і кожної серії з'явилися кнопки завантаження й офлайн-перегляду. Можна обрати пошук торентів (з фільтрами якості й пакетним вибором файлів/сезону), уже додані роздачі `TorrServer` або онлайн-плагіни з перехопленням потоку в чергу.
- **Виправлено «звук як у банці» під час підсилення:** Замість агресивного системного `LoudnessEnhancer` реалізовано власний прозорий PCM `CleanGainAudioProcessor` у конвеєрі ExoPlayer (`0 / +3 / +6 / +9 / +12 dB`) з м'яким лімітером піків та повним обходом без спотворень у режимі «Вимк».
- **Виправлено баги яскравості й життєвого циклу плеєра:** Яскравість екрана миттєво повертається до системної після виходу з плеєра, переходу в PiP або згортання; перший свайп тепер бере реальну системну яскравість; виправлено накладення PiP під час відкриття зовнішнього плеєра чи трансляції.

### Русский
- **Полноценный менеджер загрузок:** Реализована постоянная очередь загрузок на Room (`PrismDownloadManager`) с паузой и возобновлением (`HTTP Range`), загрузкой HLS `.m3u8` потоков (включая AES-128), живой скоростью и ETA, фильтрами (`Все / Активные / Готовые / Ошибки`), кнопками «Пауза для всех» / «Возобновить», режимом **Только Wi-Fi**, статистикой памяти, шарингом / внешним плеером и экспортом в общую папку `Downloads/Prism`.
- **Кнопка «Скачать» на карточке фильма, сезонах и сериях с выбором источника:** Добавлен выбор откуда качать — поиск торрентов (с фильтрами качества и пакетным выбором нескольких файлов или целого сезона), раздачи из вашего `TorrServer` или онлайн-плагины (перехват выбранного потока/плейлиста прямо в менеджер загрузок). Также добавлены бейджи «Смотреть офлайн».
- **Исправлен баг усиления звука («как в банке»):** Вместо агрессивного системного компрессора `LoudnessEnhancer` встроен прозрачный ExoPlayer PCM-процессор `CleanGainAudioProcessor` (`0 / +3 / +6 / +9 / +12 dB`) с мягким лимитером пиков и нулевым вмешательством при выключенном усилении.
- **Исправлены баги яркости и плеера:** Яркость окна мгновенно сбрасывается к системной при выходе из плеера, в PiP или сворачивании; жест яркости стартует от реального системного уровня без скачков; устранено наложение PiP при запуске внешнего плеера/трансляции; исправлено сохранение таймкода при переключении серий и очистка очереди при выходе.

## [v1.3.1]
### English
- **Live Torrent Preload & Telemetry Dialogs:** Replaced the ~10-second silent wait after selecting a torrent file with an instant **Preloading torrent** dialog displaying real-time TorrServer buffer progress (`%`, `preloaded / target` MB progress bar), download speed (`↓/s`), active/total peers, connected seeders, localized TorrServer status, elapsed timer, and a **Play now** button to jump straight into playback without waiting for 100% buffer completion.
- **Metadata Fetching Progress & Faster Polling:** Selecting a torrent card now shows live TorrServer peer/speed telemetry (`stat_string`, active peers, seeders, speed) while resolving torrent files, with faster metadata polling (`750ms` vs `1500ms`) and consistent preload dialogs in **My Torrents** too.
- **Upgraded Player Buffering HUD:** When Media3 buffers a TorrServer stream, the center HUD now shows the buffer progress bar (`%` and `MB / MB`), download speed, peers, and seeders.

### Українська
- **Живий прогрес передзавантаження торентів:** Прибрано ~10-секундну «тиху» паузу після вибору файлу в торенті — тепер одразу відкривається вікно передзавантаження зі смугою прогресу (`%` та `МБ / МБ`), швидкістю (`↓/с`), активними/усіма пірами, сідами, статусом TorrServer, таймером і кнопкою **Запустити одразу**.
- **Прогрес отримання метаданих і «Мої торенти»:** Під час додавання торента показується жива телеметрія підключення до пірів і швидкості з прискореним опитуванням (`750 мс`), а діалог передзавантаження працює також у розділі **Мої торенти**.
- **Покращений індикатор буферизації у плеєрі:** Під час буферизації потоку плеєр тепер показує шкалу заповнення буфера (`%` та `МБ / МБ`), швидкість, піри й сіди.

### Русский
- **Живой прогресс предзагрузки торрентов:** Убрана ~10-секундная «тихая» пауза при выборе файла торрента — теперь сразу открывается окно предзагрузки с прогресс-баром (`%` и `МБ / МБ`), скоростью загрузки (`↓/с`), активными/общими пирами, сидами, статусом TorrServer, таймером и кнопкой **Запустить сразу** для мгновенного старта без ожидания 100% буфера.
- **Живой статус получения файлов и «Мои торренты»:** При выборе торрента на экране поиска отображается скорость, пиры, сиды и статус TorrServer с ускоренным опросом (`750 мс`), а прогресс предзагрузки теперь также работает при запуске из раздела **Мои торренты**.
- **Улучшенный HUD буферизации в плеере:** При буферизации потока по центру плеера теперь отображается полоса прогресса предзагрузки (`%` и `МБ / МБ`), скорость, пиры и сиды.

## [v1.3.0]
### English
- **Cinema Player Upgrades:** Added hold-for-`2x` playback speed gesture, `0.5x–2.0x` speed menu, 4 video aspect/zoom modes with HUD feedback, `+85s` skip-intro pill, `LoudnessEnhancer` Dialogue Boost (`Off / +6 / +12 / +18 dB`), local `.srt`/`.vtt`/`.ass` subtitle picker, subtitle sizing/background styling, and **Cast to TV** chooser.
- **Plugins 2.0 (`SettingsApi` & `ContentRows`):** JS plugins can now register native settings (`Switch`, selection lists, text inputs) inside *Extensions & Plugins* and push custom carousels onto the Home screen.
- **Offline Downloads Manager & Episode Alerts:** Added a dedicated **Downloads** screen tracking active `DownloadManager` progress, file sizes, offline Media3 playback, and cleanup — plus a background `WorkManager` checker notifying you when tracked TV series air new episodes.
- **Full RU / UK / EN UI Localization, Shimmer & Tablet Layout:** Added live interface language switching (`Русский` / `Українська` / `English`), animated shimmer skeleton loaders on Home & Details, adaptive `NavigationRail` on tablets/foldables, adaptive poster/catalog grids, one-tap card Share sheet, and SAF JSON backup file export/import.

### Українська
- **Оновлений плеєр:** Жест утримання пальця для `2x` швидкості, меню `0.5x–2.0x`, 4 режими масштабу кадру з індикацією, кнопка `+85с` (пропуск заставки), підсилення тихих діалогів (`LoudnessEnhancer`: `+6/+12/+18 dB`), завантаження локальних субтитрів (`.srt`/`.vtt`/`.ass`) та кнопка відправки потоку на ТБ.
- **Плагіни 2.0 (`SettingsApi` і `ContentRows`):** Плагіни тепер можуть створювати власні нативні налаштування та додавати добірки на Головну.
- **Менеджер завантажень і сповіщення про серії:** Додано екран **Завантаження** з прогресом, розмірами й офлайн-переглядом, а також фоновий `WorkManager` для сповіщень про нові серії.
- **Повна локалізація (RU / UK / EN), скелетони та планшети:** Миттєве перемикання мови інтерфейсу, анімовані шиммер-скелетони замість спінера, `NavigationRail` і адаптивні сітки на широких екранах, кнопка «Поділитися» та збереження/відновлення JSON-бекапу у файл.

### Русский
- **Прокачка плеера:** Удержание пальца для `2x` скорости, выбор `0.5x–2.0x`, 4 режима масштабирования с подсказкой, кнопка `+85с` (пропуск заставки), усиление тихой речи (`LoudnessEnhancer`: `+6/+12/+18 dB`), загрузка локальных субтитров (`.srt`/`.vtt`/`.ass`) со стилизацией и кнопка отправки потока на ТВ.
- **Плагины 2.0 (`SettingsApi` и `ContentRows`):** JS-плагины теперь умеют создавать нативные настройки внутри экрана расширений и добавлять свои подборки на Главную.
- **Экран «Загрузки» и уведомления о сериях:** Добавлен менеджер загрузок с живым прогресс-баром, размером файлов, запуском офлайн-видео в плеере и удалением, а также фоновый `WorkManager` для уведомлений о выходе новых серий.
- **Полная локализация (RU / UK / EN), шиммер-скелетоны и планшеты:** Живое переключение языка интерфейса, плавные скелетоны загрузки на Главной и карточках, боковой `NavigationRail` и адаптивные сетки на планшетах, кнопка «Поделиться» и сохранение/загрузка JSON-бэкапа через файловый менеджер.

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
