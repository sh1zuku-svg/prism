# Writing Plugins for Prism (Lampa JS Runtime Guide)

Prism runs JavaScript plugins inside a headless Chromium runtime ([`PluginBridge`](../app/src/main/java/com/lampa/nativeapp/plugin/PluginBridge.kt)) backed by a real DOM, a jQuery-compatible `$` wrapper, a **CORS-free `OkHttpClient` network proxy**, and native **Jetpack Compose Material 3** UI bindings.

Because Prism has no web UI layer, plugins do not render HTML/CSS on screen — instead, Prism intercepts buttons, selection menus, modals, notifications, and player playlists and renders them natively.

> **Ready-to-use template:** see [`docs/examples/prism-hello-plugin.js`](examples/prism-hello-plugin.js).  
> You can install it directly in Prism via **Extensions & Plugins → `+`** using its raw GitHub URL:  
> `https://raw.githubusercontent.com/sh1zuku-svg/prism/main/docs/examples/prism-hello-plugin.js`

---

## Quick Start

1. Wrap startup so it works whether the plugin loads before or after boot:

```js
(function () {
    'use strict';

    function startPlugin() {
        if (window.__my_prism_plugin) return;
        window.__my_prism_plugin = true;

        Lampa.Listener.follow('full', function (e) {
            if (e.type !== 'complite') return;
            var card = e.data && e.data.movie ? e.data.movie : (e.object && e.object.movie);
            if (!card) return;

            var btn = $('<div class="full-start__button selector"><span>My Plugin</span></div>');
            btn.on('hover:enter', function () {
                Lampa.Select.show({
                    title: card.title || 'Select stream',
                    items: [
                        { title: '1080p • Stream A', subtitle: 'HLS • Original audio', selected: true, url: 'https://...' },
                        { title: '720p • Stream B', subtitle: 'MP4', url: 'https://...' }
                    ],
                    onSelect: function (item) {
                        Lampa.Player.play({
                            title: card.title,
                            url: item.url
                        });
                    }
                });
            });

            e.object.activity.render().find('.full-start__buttons').append(btn);
        });
    }

    if (window.appready) startPlugin();
    else Lampa.Listener.follow('app', function (e) {
        if (e.type === 'ready') startPlugin();
    });
})();
```

---

## Supported APIs

### 1. App & Card Lifecycle (`Lampa.Listener`)

- `'app'` event: `{ type: 'ready' }` (also sets `window.appready = true`).
- `'full'` event: `{ type: 'complite', data: { movie }, object: { movie, card, activity } }`.

Fields available on `movie` / `card`:

| Field | Type | Description |
| --- | --- | --- |
| `id` | `number` | TMDB card ID |
| `method` / `type` | `string` | `"movie"` or `"tv"` |
| `title` / `name` | `string` | Localized title |
| `original_title` / `original_name` | `string` | Original title |
| `release_date` / `first_air_date` | `string` | `YYYY-MM-DD` |
| `imdb_id` | `string` | IMDb ID (e.g. `"tt0120689"`) if available |
| `poster_path`, `backdrop_path` | `string` | TMDB image paths |
| `vote_average` | `number` | TMDB rating |
| `overview` | `string` | Description |

---

### 2. Card Action Buttons (`.full-start__buttons`)

Any element inserted into `.full-start__buttons` or `.full-start-new__buttons` inside `e.object.activity.render()` is automatically detected via `MutationObserver` and shown as a native `AssistChip` on the card detail screen (unless it has class `.hide`).

- Label comes from `innerText` / `textContent` (trimmed to 36 chars) or `data-title` / `title`.
- Tapping the chip in Android triggers both `'hover:enter'` and `'click'` handlers bound via `$`.

---

### 3. Native UI Selection & Dialogs

- **`Lampa.Select.show({ title, items, onSelect, onBack })`**  
  Opens a Material 3 `ModalBottomSheet`. Each item object supports:
  - `title` (or `name` / `label`) — primary line
  - `subtitle` (or `ghost` / `voice` / `quality`) — secondary line
  - `selected: true` — shows a checkmark
  - `separator: true` — renders a divider
- **`Lampa.Modal.open({ title, html, onBack })`**  
  Extracts text or `.selector` elements from `html` and displays them in a native bottom sheet.
- **`Lampa.Component.add(name, Creator)` + `Lampa.Activity.push({ component, title, ... })`**  
  Instantiates the component, collects `.selector` items rendered into `activity.render()`, and shows them in a bottom sheet; clicking an item triggers `hover:enter` / `click` on that node.
- **`Lampa.Noty.show(message)`**  
  Shows an Android `Toast`.

---

### 4. Player & Playlists (`Lampa.Player`)

```js
var playlist = [
    { title: 'Episode 1', url: 'https://cdn.example.com/ep1.m3u8', season: 1, episode: 1 },
    { title: 'Episode 2', url: 'https://cdn.example.com/ep2.m3u8', season: 1, episode: 2 }
];

Lampa.Player.playlist(playlist);
Lampa.Player.play({
    title: playlist[0].title,
    url: playlist[0].url,
    playlist: playlist // optional: can also pass directly here
});
```

Prism launches the native **Media3 ExoPlayer + FFmpeg decoder** (or the configured external player) with next/previous episode controls populated from `playlist`.

> **Offline Download Support (v1.4.0+):** When a user taps **Download** on a movie/series card (or episode/season) and chooses **Plugins**, Prism automatically intercepts the plugin's `Lampa.Player.play` / `Lampa.Player.playlist` call and routes single streams or episode playlists (direct HTTP/HTTPS video or VOD HLS `.m3u8`, including AES-128) straight into the **Download Manager**.

---

### 5. Native Plugin Settings (`Lampa.SettingsApi`)

Plugins can register custom preferences that Prism automatically renders as native Material 3 controls (`Switch`, selection sheet, or text input) inside **Extensions & Plugins → Plugin Settings**:

```js
Lampa.SettingsApi.addComponent({
    component: 'my_plugin',
    name: 'My Plugin'
});

Lampa.SettingsApi.addParam({
    component: 'my_plugin',
    param: {
        name: 'my_plugin_quality',
        type: 'select', // 'toggle' | 'select' | 'input'
        values: { '1080': '1080p', '720': '720p' },
        default: '1080'
    },
    field: {
        name: 'Preferred quality',
        description: 'Default stream resolution'
    },
    onChange: function (value) {
        Lampa.Noty.show('Quality: ' + value);
    }
});
```

Values are automatically persisted via `Lampa.Storage`. `removeParam({ component, param: { name } })` is also supported.

---

### 6. Custom Home Screen Carousels (`Lampa.ContentRows`)

Plugins can push custom movie/TV carousels directly onto the Prism **Home** screen (either synchronously via `results` or asynchronously via `create(callback)`):

```js
Lampa.ContentRows.add({
    name: 'my_picks',
    title: 'Plugin Picks',
    create: function (callback) {
        callback({
            results: [
                {
                    id: 435,
                    title: 'The Green Mile',
                    poster_path: '/8VG8fDNiy50H4FedGwdSVUPoaJe.jpg',
                    vote_average: 8.5,
                    method: 'movie' // or 'tv'
                }
            ]
        });
    }
});
```

---

### 7. CORS-Free Networking & Storage

All HTTP calls are routed through Prism's native `OkHttpClient` (with mobile browser `User-Agent`, redirects enabled, and **no browser CORS blocks**):

- `new Lampa.Reguest().silent(url, onSuccess, onError, params, headers)` / `.native(...)`
- `Lampa.Network.silent(url, onSuccess, onError)`
- `fetch(url, init)`
- `XMLHttpRequest`
- `$.ajax`, `$.get`, `$.getJSON`, `$.post`
- `Lampa.Utils.putScript(urls, onOk, onErr)` / `Lampa.Utils.putScriptAsync(urls)` (fetches and evaluates additional JS dependencies)

Persistent key-value storage backed by Android `SharedPreferences`:

- `Lampa.Storage.get(key, fallback)` / `.value(key, fallback)` / `.field(key)`
- `Lampa.Storage.set(key, value)` (automatically fires `Lampa.Storage.listener` `'change'` events)
- `Lampa.Storage.cache(key, max, empty)`
- `Lampa.Storage.add(key, item)` / `.remove(key)`

---

### 8. Utility & Platform APIs

- `Lampa.Platform.is('android')` → `true` (`tv()`, `desktop()`, `mouse()` → `false`)
- `Lampa.Manifest` (`app_version`, `app_digital: 300`, `cub_domain: 'cub.best'`)
- `Lampa.Base64.encode(str)` / `.decode(str)` (UTF-8 safe)
- `Lampa.Utils`: `time`, `hash`, `uid`, `secondsToTime`, `capitalizeFirstLetter`, `protocol`, `parseTime`, `bigNumberToShort`
- `Lampa.Arrays`: `clone`, `extend`, `getKeys`, `insert`, `remove`
- `Lampa.Template`: `add`, `get`, `js`, `all`

---

## Known Limitations

- **No custom HTML/CSS screens:** CSS themes and custom HTML card DOM layouts are not rendered directly in the native UI. Build plugins around `.full-start__buttons`, `Lampa.Select`, `Lampa.Modal`, `Lampa.Activity` `.selector` lists, `Lampa.SettingsApi`, `Lampa.ContentRows`, and `Lampa.Player`.
- **Account stub in JS sandbox:** `Lampa.Account.logged()` returns `false` inside the JS sandbox (use native CUB Account in Prism settings, and `Lampa.Storage` for plugin settings).
- **Debugging:** Open **Extensions & Plugins → Journal (`Журнал`)** inside Prism to inspect loaded scripts and any JS exceptions or HTTP errors.

---

## Разработка плагинов для Prism (RU / UA)

- **RU:** Плагины работают в headless-движке [`PluginBridge`](../app/src/main/java/com/lampa/nativeapp/plugin/PluginBridge.kt) с реальным DOM, `$`, сетевым прокси через `OkHttpClient` (без CORS) и сохранением в `Lampa.Storage`. Доступны нативные кнопки в `.full-start__buttons`, меню через `Lampa.Select.show` / `Lampa.Modal.open` / `.selector` в `Activity`, нативные настройки через `Lampa.SettingsApi`, собственные подборки на Главной через `Lampa.ContentRows.add`, а вызовы `Lampa.Player.play` / `playlist` поддерживают не только плеер, но и автоматический перехват в **Менеджер загрузок** (MP4/MKV и HLS `.m3u8`). Готовый шаблон: [`docs/examples/prism-hello-plugin.js`](examples/prism-hello-plugin.js). Ошибки и статус загрузки видны в **Расширения и плагины → Журнал**.
- **UA:** Плагіни працюють у headless-рушії [`PluginBridge`](../app/src/main/java/com/lampa/nativeapp/plugin/PluginBridge.kt) з реальним DOM, `$`, мережевим проксі через `OkHttpClient` (без CORS) і збереженням у `Lampa.Storage`. Підтримуються кнопки в `.full-start__buttons`, меню через `Lampa.Select.show` / `Lampa.Modal.open` / `.selector` в `Activity`, нативні налаштування `Lampa.SettingsApi`, добірки на Головній через `Lampa.ContentRows.add`, а виклики `Lampa.Player.play` / `playlist` також працюють із новим **Менеджером завантажень** (MP4/MKV та HLS `.m3u8`). Готовий приклад: [`docs/examples/prism-hello-plugin.js`](examples/prism-hello-plugin.js).
