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

Тесты (RSSI-фильтр, маппинг в индекс близости — вся логика, не требующая эмулятора):

```bash
./gradlew testDebugUnitTest
```

Lint:

```bash
./gradlew lintDebug
```

`android/local.properties` со своим `sdk.dir` создаётся локально и не
коммитится (см. `.gitignore`).

## Архитектура (кратко)

- **UI**: Jetpack Compose, MVVM без DI-фреймворка (не нужен на этапе MVP).
- **Активный поиск** (`search/ActiveSearchService.kt`) — типизированный
  Foreground Service (`connectedDevice`), живёт только пока открыт экран
  поиска; низколатентное сканирование `BluetoothLeScanner` в
  `scan/BleScanner.kt`.
- **Фоновый контур** (`background/DeviceDisconnectReceiver.kt`) — никакого
  постоянного сканирования. Реагирует на системный
  `ACTION_ACL_DISCONNECTED` для уже сопряжённых устройств, разово
  запрашивает координаты через `FusedLocationProviderClient` и пишет запись
  в Room (`data/`).
- **Фильтрация сигнала** (`signal/RssiFilter.kt`) — отсечение выбросов
  скользящим окном + 1D-фильтр Калмана, на выходе — Proximity Score 0–100,
  а не «метры». Полностью покрыто unit-тестами
  (`app/src/test/.../RssiFilterTest.kt`).
- **Звуковой сигнал** (`search/FmpGattClient.kt`) — перед показом кнопки
  «Включить звук» проверяется наличие Immediate Alert Service (Find Me
  Profile) на устройстве; без FMP кнопка отключается с честным пояснением
  вместо бесконечного «Подключение…».
- **Онбординг** (`onboarding/OnboardingScreen.kt`) — честно предупреждает об
  ограничениях Bluetooth (не проходит сквозь стены/металл/воду, не находит
  разряженные устройства и наушники в закрытом кейсе, сила сигнала — это не
  метры) до того, как пользователь начнёт пользоваться приложением.

## CI/CD

- `.github/workflows/android-ci.yml` — на каждый push/PR: unit-тесты, lint,
  сборка debug APK.
- `.github/workflows/release.yml` — при бампе `versionName` в
  `android/app/build.gradle.kts` в `master` — сборка и GitHub Release с APK.
- `.github/workflows/dependency-review.yml` + `.github/dependabot.yml` —
  проверка новых зависимостей в PR и еженедельные обновления версий.
