<p align="center">
  <img src="assets/banner.png" alt="Entitled" width="100%" />
</p>

<p align="center">
  Standalone Meta Quest launcher and on-device sideloader. No PC needed after install.
</p>

## What it does

- **App launcher** with 16:9 covers for VR games and compact icons for regular apps, custom groups, sorting, playtime tracking, source badges, and global search.
- **On-device sideloader** that pulls the latest public mirror config from a Telegram channel (or manual JSON), downloads and extracts multi-part `.7z` releases with OBB placement, and handles signature mismatches when updating.
- **Live headset telemetry** via a compact top status bar and dropdown showing real battery wattage (including plugged-in draining detection), charger limits, SoC/GPU temperature & load, live CPU clocks, thermal headroom, Wi-Fi link speed, local IP, LAN/internet ping, RAM, and storage.
- **Modern Horizon OS support** (tested on v210) with controller `B`/`Y`/`Menu` shortcuts, optional launch on boot, and built-in GitHub Releases self-updates.

## Install

If you're starting from a stock Quest:

### 1. Turn on Developer Mode

1. Create a developer organization at [developers.meta.com](https://developers.meta.com/horizon/manage/organizations/create/) with your Meta account.
2. Open the **Meta Horizon** mobile app -> **Menu -> Devices -> your Quest -> Headset Settings -> Developer Mode**, and turn it on.
3. Reboot the headset.

### 2. Sideload the APK

Grab the latest `entitled-<version>.apk` from [Releases](https://github.com/sobakintech/entitled-launcher/releases):

- **SideQuest:** Install [SideQuest (Advanced Installer)](https://sidequestvr.com/setup-howto), plug in your Quest over USB-C, accept **Allow USB debugging** inside the headset, then use **Install APK file from folder** to pick the APK.
- **ADB:** With [Platform Tools](https://developer.android.com/tools/releases/platform-tools) installed and USB debugging allowed:
  ```bash
  adb install -r entitled-<version>.apk
  ```
- **Already have a file manager on Quest?** Download the APK in the Quest browser and install it directly.

### 3. Open it

Open **Library -> Unknown Sources**, launch **`➜ Entitled`** at the top of the list, and run through the quick setup.

## Mirror config

By default, Entitled fetches the latest public mirror JSON (`baseUri` and `password`) from the public web preview of the [`@the_vrSrc`](https://t.me/s/the_vrSrc) Telegram channel. You don't need Telegram installed or an account.

To point it at a different public Telegram channel, paste a mirror JSON manually, or enter an `X-API-Key`, open **Settings -> Sideloading**.

## Building from source

Requires JDK 17 and the Android SDK (`compileSdk 36`, `minSdk 29`, `targetSdk 34`).

```bash
git clone https://github.com/sobakintech/entitled-launcher.git
cd entitled-launcher
./gradlew assembleRelease
```

The APK lands at `app/build/outputs/apk/release/app-release.apk`. Versions come from the build timestamp (`yyMMddHH`, e.g. `26120519`).

To bake default mirror credentials into a build, add them to `local.properties` (gitignored) or pass the matching env vars:

```properties
vrsrc.apiKey=...
vrsrc.clientId=...
vrsrc.buildSecret=...
```

For custom release signing in [release.yml](.github/workflows/release.yml), set `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` as repo secrets (falls back to debug signing if unset).

## Credits

- [threethan](https://github.com/threethan) for Horizon OS v202+ launching notes and [MetaMetadata](https://github.com/threethan/MetaMetadata)
- [7-Zip-JBinding-4Android](https://github.com/omicronapps/7-Zip-JBinding-4Android) for on-device `.7z` extraction

## License

Copyright (C) 2026 sobakintech

Licensed under the [GNU General Public License v3.0](LICENSE).
