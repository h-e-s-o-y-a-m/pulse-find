# PulseFind

Bluetooth-трекер для Android: находит поблизости BLE-устройства, показывает
сглаженный индекс близости (Холодно / Тепло / Горячо) вместо шумных сырых
дБм, и запоминает точку последнего сигнала для уже сопряжённых устройств.

Продуктовый и технический контекст — в
[docs/tech-spec-summary.md](docs/tech-spec-summary.md) (конспект
«Технической спецификации» и «Анализа отзывов Bluetooth-трекеров», на
которых основана архитектура ниже).

## Структура репозитория

```
android/    — Android-приложение (Kotlin + Jetpack Compose)
design/     — исходники иконки и макета, сгенерированные ассеты
docs/       — конспект технической спецификации
```

## Сборка и запуск

```bash
cd android
./gradlew assembleDebug
```

Юнит-тесты (RSSI-фильтр, маппинг в индекс близости, парсинг настроек,
сортировка списка устройств, разрешения по версии SDK — вся логика, не
требующая эмулятора):

```bash
./gradlew testDebugUnitTest
```

Инструментальный тест Room DAO (нужен подключённый эмулятор/устройство):

```bash
./gradlew connectedDebugAndroidTest
```

Lint:

```bash
./gradlew lintDebug
```

`android/local.properties` со своим `sdk.dir` создаётся локально и не
коммитится (см. `.gitignore`).

## Архитектура (кратко)

- **UI**: Jetpack Compose, без DI-фреймворка (не нужен на этапе MVP).
  Навигация — свой стек экранов в `PulseFindApp.kt` (push/pop + `BackHandler`),
  не Jetpack Navigation — экранов мало, а стек нужен в первую очередь ради
  корректного системного жеста «назад» (см. `Screen` sealed class).
- **Экраны**: `scan/ScanScreen.kt` (радар + список), `search/ActiveSearchScreen.kt`
  (гейдж для одного устройства), `history/HistoryScreen.kt`,
  `settings/SettingsScreen.kt`, `onboarding/OnboardingScreen.kt`,
  `permissions/PermissionsScreen.kt`.
- **Активный поиск** (`search/ActiveSearchService.kt`) — типизированный
  Foreground Service (`connectedDevice`), живёт только пока открыт экран
  поиска; низколатентное сканирование `BluetoothLeScanner` в
  `scan/BleScanner.kt`, с защитой от троттлинга `startScan()` на Android 9+.
- **Фоновый контур** (`background/DeviceDisconnectReceiver.kt`) — никакого
  постоянного сканирования. Реагирует на системный
  `ACTION_ACL_DISCONNECTED` для уже сопряжённых устройств, разово
  запрашивает координаты через `FusedLocationProviderClient` (с `goAsync()`,
  чтобы процесс не убили раньше, чем придёт результат) и пишет запись
  в Room (`data/`).
- **Фильтрация сигнала** (`signal/RssiFilter.kt`) — отсечение выбросов
  скользящим окном + 1D-фильтр Калмана, на выходе — Proximity Score 0–100
  и пороги `PROXIMITY_WARM_THRESHOLD`/`PROXIMITY_HOT_THRESHOLD` (единый
  источник правды для текста уровня и цветных дуг гейджа), а не «метры».
  Полностью покрыто unit-тестами (`app/src/test/.../RssiFilterTest.kt`).
- **Звуковой сигнал** (`search/FmpGattClient.kt`) — перед показом кнопки
  «Включить звук» проверяется наличие Immediate Alert Service (Find Me
  Profile) на устройстве, с таймаутом на саму проверку; без FMP кнопка
  отключается с честным пояснением вместо бесконечного «Подключение…».
- **Онбординг** (`onboarding/OnboardingScreen.kt`) — честно предупреждает об
  ограничениях Bluetooth (не проходит сквозь стены/металл/воду, не находит
  разряженные устройства и наушники в закрытом кейсе, сила сигнала — это не
  метры) до того, как пользователь начнёт пользоваться приложением. Можно
  пересмотреть в любой момент через Настройки.
- **Настройки** (`settings/AppPreferences.kt` + `SettingsScreen.kt`) — один
  DataStore-файл на всё приложение (второй файл того же имени крашит
  процесс — см. комментарий в `AppPreferences.kt`), фильтр «Все /
  Сопряжённые», статус разрешений, очистка истории.

## CI/CD

- `.github/workflows/android-ci.yml` — на каждый push/PR: unit-тесты, lint,
  сборка debug APK.
- `.github/workflows/release.yml` — при бампе `versionName` в
  `android/app/build.gradle.kts` в `master` — сборка и GitHub Release с APK.
- `.github/workflows/dependency-review.yml` + `.github/dependabot.yml` —
  проверка новых зависимостей в PR и еженедельные обновления версий.
