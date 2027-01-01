# Contributing to Prism

Thank you for your interest in contributing to **Prism**!

## How to Contribute

1. Fork the repository (`sh1zuku-svg/prism`).
2. Create a feature branch: `git checkout -b feat/my-feature`.
3. Follow Kotlin official code style and Material 3 / Jetpack Compose conventions.
4. Ensure all unit tests and debug APK build pass before opening a PR:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
5. Open a Pull Request describing your changes clearly.

## Contribution Ideas

- Additional localizations and string externalization
- Embedded Media3 player enhancements (external `.srt`/`.ass` subtitle picker, equalizer)
- Extended `PluginBridge.kt` JS compatibility for community Lampa plugins
- Additional Material You widgets (Upcoming TV Timetable)
