# Contributing to Lampa Native

Спасибо за интерес к развитию **Lampa Native**!

## Как внести вклад

1. Сделайте Fork репозитория.
2. Создайте ветку для вашей задачи: `git checkout -b feat/my-feature`.
3. Следуйте стилю кода Kotlin (`kotlin.code.style=official`) и Material 3 / Jetpack Compose.
4. Перед отправкой PR убедитесь, что тесты и сборка проходят:
   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```
5. Откройте Pull Request с понятным описанием изменений.

## Идеи для контрибуций

- Дополнительная локализация (украинский, английский и др. языки)
- Улучшения встроенного Media3-плеера (PiP, жесты громкости и яркости, загрузка внешних субтитров)
- Расширение совместимости JS Plugin Bridge (`PluginBridge.kt`)
- Виджеты рабочего стола Android
