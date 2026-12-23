# Архитектура

Для тех, кто меняет код. Причины решений — в [конспекте технической спецификации](tech-spec-summary.md), описание приложения и сборка — в [README](../README.ru.md).

## Структура репозитория

```
android/    Android-приложение (Kotlin, Jetpack Compose)
design/     исходники иконки и макета
docs/       документация и скриншоты
```

Пути к файлам ниже указаны от `android/app/src/main/java/com/hes0yam/pulsefind/`.

## Интерфейс

Экраны написаны на Jetpack Compose, DI-фреймворка нет. Навигация — собственный стек в `PulseFindApp.kt` (`push`/`pop` и `BackHandler`), чтобы системный жест «назад» возвращал на предыдущий экран.

| Экран | Файл |
|---|---|
| Введение | `onboarding/OnboardingScreen.kt` |
| Запрос разрешений | `permissions/PermissionsScreen.kt` |
| Сканирование | `scan/ScanScreen.kt`, радар — `scan/RadarView.kt` |
| Активный поиск | `search/ActiveSearchScreen.kt` |
| История | `history/HistoryScreen.kt` |
| Настройки | `settings/SettingsScreen.kt` |

## Сканирование

`search/ActiveSearchService.kt` — foreground service с типом `connectedDevice`. Его запускает и останавливает кнопка на экране сканирования. Сервис владеет `scan/BleScanner.kt`, экраны читают из него список устройств, а активный поиск ещё и сообщает, какое устройство выбрано.

`BleScanner` сканирует в режиме `SCAN_MODE_LOW_LATENCY`. При открытом активном поиске сопряжённого устройства сканирование сужается до его адреса. Android 9 и новее блокирует слишком частые вызовы `startScan()`, поэтому сканер не меняет фильтр, если за последние 30 секунд уже было 5 запусков.

Несопряжённое устройство может сменить адрес. Если рекламный пакет с тем же именем и данными пришёл с другого адреса, сканер переносит выбор на него.

## Обработка сигнала

`signal/RssiFilter.kt` отбрасывает выбросы в скользящем окне, сглаживает силу сигнала фильтром Калмана и переводит её в близость от 0 до 100 %. Там же заданы пороги «Тепло» и «Горячо», по которым строятся и подписи, и цветные дуги шкалы.

## Звуковой сигнал

`search/FmpGattClient.kt` подключается к устройству и ищет сервис Immediate Alert из профиля Find Me. Если сервиса нет или устройство не ответило за 6 секунд, кнопка звука остаётся неактивной.

## Место последней связи

`background/DeviceDisconnectReceiver.kt` получает системное событие `ACTION_ACL_DISCONNECTED`. Для сопряжённого устройства он один раз запрашивает координаты через `FusedLocationProviderClient`, пишет запись в базу Room (`data/`) и показывает уведомление. `goAsync()` удерживает процесс, пока определяются координаты.

## Настройки

Доступ ко всем настройкам — через `settings/AppPreferences.kt`. Все, кроме языка, лежат в одном файле DataStore; второй DataStore с тем же именем приводит к падению приложения.

Язык на Android 13 и новее хранит сама система, на более старых версиях — AppCompat.

## Языки

Английские тексты лежат в `res/values/strings.xml`, русские — в `res/values-ru/strings.xml`. Английский используется и для телефонов на других языках. Уведомления берут тексты через `ContextCompat.getContextForLanguage()`, потому что сервис и приёмник до Android 13 не знают о языке, выбранном в приложении.

При смене языка экран пересоздаётся, поэтому `PulseFindApp.kt` сохраняет стек экранов (кроме активного поиска).

Чтобы добавить язык, нужны новый `values-<код>/strings.xml` с кодом языка в `ui_language` (по нему форматируются даты и числа), название языка в `values/strings.xml`, значение в `AppLanguage`, строка в списке на экране настроек, запись в `res/xml/locales_config.xml` и код в `resourceConfigurations` в `android/app/build.gradle.kts`.

## CI и релизы

- [`android-ci.yml`](../.github/workflows/android-ci.yml): модульные тесты, lint и сборка debug APK.
- [`release.yml`](../.github/workflows/release.yml): при отправке в `master` сравнивает `versionName` из `android/app/build.gradle.kts` в последнем коммите и в предыдущем. Если версия изменилась, запускает модульные тесты, собирает debug APK и создаёт GitHub Release. Поднимайте версию последним коммитом.
- [`dependency-review.yml`](../.github/workflows/dependency-review.yml): проверяет новые зависимости в pull request.
