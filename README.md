<div align="center">

<img src="docs/icon.png" width="120" alt="Lampa Native Icon" />

# Lampa Native (Material You)

**Нативное open-source Android-приложение для каталога Lampa на Kotlin, Jetpack Compose и Material 3**

[![Android CI](https://github.com/sh1zuku-svg/lampa-native/actions/workflows/android-ci.yml/badge.svg)](https://github.com/sh1zuku-svg/lampa-native/actions/workflows/android-ci.yml)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![MinSDK](https://img.shields.io/badge/Min%20SDK-24%20(Android%207.0)-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

</div>

---

## ✨ О проекте

В отличие от классического Android-клиента Lampa (который является WebView-обёрткой над веб-сайтом), **Lampa Native** — это полностью нативное приложение под смартфоны с дизайном **Material You** (динамические цвета обоев Android 12+, тёмная, светлая и AMOLED-темы, плавные списки и жесты).

Приложение переносит всю функциональность экосистемы Lampa в быстрый нативный интерфейс.

## 🚀 Основные возможности

- **🎨 Material You и адаптивный дизайн под телефон**
  - Поддержка Dynamic Color (Android 12+), 5 встроенных цветовых палитр и AMOLED Black.
  - Удобная нижняя навигация (`Главная`, `Каталог`, `Поиск`, `Закладки`, `Ещё`).
- **🎬 Каталоги TMDB и CUB**
  - Главный экран с Hero-каруселью, блоком «Продолжить просмотр» с прогрессом и подборками.
  - Разделы: **Лента**, **Фильмы**, **Сериалы**, **Мультфильмы**, **Мультсериалы**, **Аниме**, **Релизы**, **Подборки CUB**, **Персоны**.
  - **Расширенный фильтр (Discover)**: тип контента, жанры, рейтинг, годы, язык, сортировка.
  - Поддержка прокси TMDB (API и изображения), фильтра «Только релизы» и автоматической проверки живых зеркал CUB.
- **🔎 Глобальный поиск**
  - Поиск по фильмам, сериалам, персонам и (опционально) сразу по торрент-парсерам, с историей запросов.
- **📄 Полная карточка фильма / сериала**
  - Описание, рейтинги TMDB, **реакции CUB** (голосование и статистика), **комментарии CUB** (просмотр и отправка).
  - Закладки и статусы (`Избранное`, `Нравится`, `Смотреть позже`, `Смотрю`, `Просмотрено`, `Запланировано`, `Отложено`, `Брошено`).
  - Сезоны и серии с отметками просмотра, трейлеры, актёры/режиссёры, коллекции, рекомендации и похожие.
- **🧲 Торренты: Jackett, Prowlarr и TorrServer**
  - Поиск раздач через **Jackett**, **Prowlarr** или встроенный поиск **TorrServer** (Rutor / Torznab), включая резервные ссылки.
  - Умный парсер названий релизов: фильтры по качеству (`4K`, `1080p`, `720p`), `HDR`, `Dolby Vision`, озвучкам, субтитрам, трекерам и сортировка.
  - Полная интеграция с **TorrServer MatriX** (список файлов, предзагрузка, отметки просмотра, экран «Мои торренты») или передача в стороннее приложение TorrServe.
- **▶️ Встроенный плеер Media3 (ExoPlayer)**
  - Поддержка HLS / MKV / MP4 / потоков TorrServer (включая Basic Auth).
  - Сохранение и восстановление таймкодов (`Продолжать` / `Спрашивать` / `С начала`), выбор аудиодорожек, субтитров, скорости, масштаба и запуск во внешнем плеере.
- **📅 Библиотека, Расписание и Аккаунт CUB**
  - Календарь выхода новых серий, подписки, уведомления, достижения, история просмотров.
  - Вход в CUB по Email/паролю, коду устройства (`/activate`) или 6-значному коду, переключение профилей (включая детский), синхронизация закладок.
  - Экспорт и импорт резервной копии настроек/закладок в JSON.
- **🧩 Расширения и плагины**
  - Каталог расширений CUB и добавление пользовательских JS-плагинов по URL с фоновым `PluginBridge` (полифилл `window.Lampa` для подключения источников к нативному плееру).

## 🏗 Архитектура

```mermaid
flowchart LR
    UI["Jetpack Compose UI (Material You)"] --> Repo["LampaRepository"]
    Repo --> Room["Room DB (Закладки, Таймкоды, История, Расписание)"]
    Repo --> DS["DataStore (Настройки и Аккаунт CUB)"]
    Repo --> TMDB["TmdbApi (Каталог и Детали)"]
    Repo --> CUB["CubApi + LampaMirrors"]
    UI --> Parser["TorrentParserClient (Jackett / Prowlarr / TorrServer)"]
    UI --> TS["TorrServerClient (HTTP API + Streams)"]
    UI --> Player["Media3 ExoPlayer"]
    UI --> Bridge["PluginBridge (JS Sandbox)"]
```

## 🛠 Технологический стек

- **Язык:** Kotlin 2.0
- **UI:** Jetpack Compose, Material 3 (`dynamicDarkColorScheme` / `dynamicLightColorScheme`), Navigation Compose
- **Сеть и сериализация:** OkHttp 4, Kotlinx Serialization JSON, Coil
- **Хранение:** Room, DataStore Preferences
- **Видео:** AndroidX Media3 (ExoPlayer + HLS + UI)
- **Сборка и CI:** Gradle 8.8 (Kotlin DSL + Version Catalog), GitHub Actions

## 📦 Сборка из исходников

```bash
git clone https://github.com/sh1zuku-svg/lampa-native.git
cd lampa-native
./gradlew testDebugUnitTest assembleDebug
```

Готовый APK будет находиться в `app/build/outputs/apk/debug/app-debug.apk`.

## ⚖️ Правовая информация

Приложение не хранит и не распространяет медиафайлы. Вся информация о фильмах и сериалах загружается из публичного API [TMDB](https://www.themoviedb.org/) и открытых сервисов пользователя.
