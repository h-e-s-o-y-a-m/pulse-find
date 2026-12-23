<div align="center">

<img src="docs/screenshots/icon.png" width="112" alt="">

# PulseFind

**Find Bluetooth devices by signal strength on Android**

[![CI](https://github.com/h-e-s-o-y-a-m/pulse-find/actions/workflows/android-ci.yml/badge.svg)](https://github.com/h-e-s-o-y-a-m/pulse-find/actions/workflows/android-ci.yml)
[![Release](https://img.shields.io/github/v/release/h-e-s-o-y-a-m/pulse-find?label=release&color=1FD8A6)](https://github.com/h-e-s-o-y-a-m/pulse-find/releases/latest)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-17222E)

**English** · [Русский](README.ru.md)

<img src="docs/screenshots/en/hero.webp" alt="Scan, Active search and History screens">

</div>

PulseFind helps you find earbuds, a watch, a fitness band or a tag that you left somewhere nearby. It shows whether the signal gets stronger or weaker as you walk around the room. For paired devices it also remembers where the connection was lost.

## Screens

| Device found | Introduction | Settings |
|:---:|:---:|:---:|
| <img src="docs/screenshots/en/found.webp" width="220" alt="Active search, device found"> | <img src="docs/screenshots/en/onboarding.webp" width="220" alt="Introduction"> | <img src="docs/screenshots/en/settings.webp" width="220" alt="Settings"> |

Screenshots show demo data.

| Screen | What you get |
|---|---|
| **Scan** | A radar and a list of nearby Bluetooth LE devices: name, address, signal strength and proximity in percent. You can show paired devices only |
| **Active search** | A proximity gauge for one device, vibration, a sound alert and the coordinates of the last location |
| **History** | Coordinates and time of paired device disconnections, up to the 500 latest records |
| **Settings** | Device filter, language, permission status, replaying the introduction, clearing the history |

## How to search

1. Turn on Bluetooth and location on the phone, tap **Start scan** and select a device in the list.
2. Walk around the room slowly. The stronger the signal, the closer the needle is to the green zone and the faster the vibration.
3. If the device can play a sound on command, the **Play sound** button becomes available in a few seconds. If it cannot or does not respond, the button stays disabled.
4. When the signal gets strong and stays strong for a second and a half, “Device found!” appears.
5. Go back to the list and tap **Stop**. Until then the scan keeps running and using the battery, even if you leave the app.

If the text under the gauge says “No signal update for…” or “The BLE address may have changed…”, the needle shows an old value. In the second case, select the device in the list again.

On the radar, devices with a stronger signal are closer to the center. The direction of a dot means nothing: the app cannot tell which side the signal comes from.

## Last location

When a paired device disconnects from the phone, PulseFind gets the coordinates once, saves them to History and sends a notification. This happens on every disconnection, including when you turn the earbuds off yourself. It does not need constant scanning in the background.

It needs Google Play services, location turned on and precise location access, and on Android 10 or newer also background access (“Allow all the time”). If the phone does not get the coordinates within 8 seconds, nothing is saved.

## What it cannot do

> [!IMPORTANT]
> PulseFind does not show the distance in meters. The signal bounces off walls and furniture and gets weaker behind a person's body, so it cannot give an exact distance.

- Find a device that is off or out of battery, or earbuds in a closed case if the case has no Bluetooth of its own.
- See a device that does not send Bluetooth Low Energy signals. Some earbuds never do, or stop while they are connected to a phone.
- Replace a GPS tracker: search works only within Bluetooth range.
- Reliably recognize other people's or unpaired devices: many of them regularly change their Bluetooth address and do not report a name.

## Privacy

The app has no internet permission, no accounts, no ads and no analytics. History stays on the phone. If Android backup is turned on, history may be included in the backup along with data from other apps. You can delete the history from the phone in PulseFind settings.

## Install

1. Download `PulseFind-<version>.apk` from the [latest release](https://github.com/h-e-s-o-y-a-m/pulse-find/releases/latest) and open it on a phone with Android 8.0 or newer. If Android asks, allow installing apps from this source.
2. Allow access to Bluetooth, precise location and notifications. The scan screen does not open without these permissions.
3. To save the last location, choose “Allow all the time” for location. If you skipped that request, open **Settings → Open app settings** in PulseFind.

The app is in English and Russian. It follows the phone's language and uses English if that language is not supported. You can also choose the language in **Settings**. The theme is dark.

## Build

You need JDK 17 and Android SDK Platform 34. Set the SDK path in `android/local.properties` (`sdk.dir=…`) or in the `ANDROID_HOME` variable.

```bash
cd android
./gradlew assembleDebug
```

The APK is in `android/app/build/outputs/apk/debug`.

Before a pull request, run the unit tests and lint:

```bash
./gradlew testDebugUnitTest lintDebug
```

The database test runs separately, on a connected phone or emulator:

```bash
./gradlew connectedDebugAndroidTest
```

## Documentation

These documents are in Russian.

- [Architecture](docs/architecture.md): what the app consists of and how releases are made
- [Technical specification summary](docs/tech-spec-summary.md): the reasons behind the decisions
- [Instructions for AI agents](AGENTS.md)
