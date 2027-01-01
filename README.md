# Smart TV Home

[![Build APK](https://github.com/AdarshPandey721/smart-tv-home/actions/workflows/build-apk.yml/badge.svg)](https://github.com/AdarshPandey721/smart-tv-home/actions/workflows/build-apk.yml)

A lightweight, ad-free Android TV / Google TV launcher forked from [CleanYourTV](https://github.com/Gathin23/cleanyourtv) (`v3.8` base) with a **Quick Actions dropdown** on the top-bar reorder (`↑↓`) button for fast access to **Reorder**, **Bluetooth**, and **Cast / Miracast** on TCL Google TV sets (tested on TCL G07, Android 11).

| | | |
|---|---|---|
| ![Home screen with nature wallpaper](docs/screenshots/home-nature.png) | ![Home screen with sunset wallpaper](docs/screenshots/home-sunset.png) | ![Quick Actions dropdown menu](docs/screenshots/quick-actions-menu.png) |

## Key Features

- **Quick Actions dropdown (tune/sliders button)**: Pressing the sliders pill opens a glass dropdown menu with:
  - **Reorder** — enters tile reorder mode
  - **Bluetooth** — opens TV Remotes & Accessories / Bluetooth settings
- **TCL G07 remote support**: Includes `settings_key_scancodes` `561` (IR Gear button) in `config.xml`; enable `HomeKeyService` over ADB to remap Gear/Netflix/YouTube/Prime buttons via `config.json` (`settings_key_keycodes`, `app_keys`).
- **Apple TV-style glass UI**: Dock row, ambient glow matching the focused app, frosted top-bar pills, floating glass highlight, optional rotating wallpapers, and drifting Clock screensaver.
- **Optional Weather line (Open-Meteo)**: Disabled by default (**zero** network calls unless enabled in `config.json`). Set:
  ```json
  {
    "weather_enabled": true,
    "weather_city": "Your City",
    "weather_lat": 0.0,
    "weather_lon": 0.0
  }
  ```
  Displays `Your City  ·  24°  ·  Clear` right below the clock/date (30-minute refresh cache, no API key required; coordinates are optional if `weather_city` is set — geocodes via Open-Meteo).
- **No network calls by default**: Fully offline unless `weather_enabled` is explicitly `true`.
- **Themeable without rebuilding**: Push `config.json` and wallpapers via `ThemeProvider`.

## Verified TCL G07 Activity Mapping

| Menu Item | Primary Activity | Fallback Activity |
|---|---|---|
| **Bluetooth** | `com.android.tv.settings/com.tcl.android.tv.settings.accessories.AccessoriesActivity` | `com.android.tv.settings/.accessories.AddAccessoryActivity` |

If neither component is available on a device, a short toast message is displayed instead of crashing.

## Cloud Build & Download APK

GitHub Actions automatically builds both APKs on every push to `main` (and on manual `workflow_dispatch` with `build_target`: `both`, `launcher`, or `voice`) using JDK 17 and Android SDK 34:

1. Open the [**Releases**](https://github.com/AdarshPandey721/smart-tv-home/releases) page to download the latest:
   - **`smart-tv-home-v3.8.<run>.apk`** (Launcher, default `applicationId`: `com.adarsh.tvhome`)
   - **`tv-voice-v1.0.<run>.apk`** (Optional **TV Voice** helper, `applicationId`: `com.adarsh.tvvoice`)
2. **Side-by-side safe install**: By default, the launcher builds under `com.adarsh.tvhome`, so it installs cleanly alongside an existing `com.gathin.tvhome` launcher without replacing or conflicting with its signing key.
3. Install over ADB:
   ```sh
   adb install -r smart-tv-home-v3.8.<run>.apk
   adb install -r tv-voice-v1.0.<run>.apk
   adb shell pm grant com.adarsh.tvvoice android.permission.RECORD_AUDIO
   ```
4. To build only one APK or a custom `applicationId`, trigger **Actions → Build APK → Run workflow**.

## Voice Assistant Choice (`voice-helper/`)

You can keep the TV's default Google Assistant, **or** install the optional lightweight **TV Voice** overlay (`com.adarsh.tvvoice`, zero background services, zero external dependencies):

| Action | Example Commands (EN / Hindi / Hinglish) |
|---|---|
| **Play on SmartTube** | `"play lofi beats"`, `"kesariya chalao"`, `"hanuman chalisa bajao"`, `"smarttube comedy"` |
| **Play on YouTube** | `"youtube news live"`, `"play music on youtube"` |
| **Open any installed app** | `"open netflix"`, `"movie box kholo"`, `"smarttube open"`, `"cx file explorer"`, `"localsend"`, `"usb"` |
| **Volume / Mute** | `"volume up"`, `"awaz badhao"`, `"volume down"`, `"awaz kam"`, `"mute"`, `"chup"`, `"unmute"` |
| **Weather (Open-Meteo)** | `"weather"`, `"mausam"`, `"temperature"`, `"barish"`, `"garmi"`, `"thandi"` |
| **TCL Live Channels** | `"live tv"`, `"channels"`, `"tcl channel"`, `"tv chalao"` |
| **Bluetooth / Accessories** | `"bluetooth"`, `"pair remote"` |
| **Settings / Home** | `"settings"`, `"home"`, `"ghar"` |

Toggle between **`EN`** (`en-IN`) and **`HI`** (`hi-IN`) right on the floating overlay. See [`voice-helper/README.md`](voice-helper/README.md) for details.

## Building Locally

Requires **JDK 17–22** and **Android SDK Platform 34** with **Build-Tools 34.0.0**:

```sh
cd launcher
./gradlew assembleDebug -PlauncherApplicationId=com.adarsh.tvhome
```

The output APK is written to `launcher/app/build/outputs/apk/debug/app-debug.apk`.

## Privacy

- Zero analytics, no telemetry, no accounts. Network access (`INTERNET`) is used **only** when `weather_enabled: true` is set in `config.json` to query Open-Meteo.
- Keep your personal TV backups, IPs, coordinates, and change logs in a **separate Private repo** — never commit them to a public repository.
- This repository contains no device IPs, backups, signing keys, or personal configuration files.

## Credits & License

- Forked from [Gathin23/cleanyourtv](https://github.com/Gathin23/cleanyourtv) — **MIT License**, `Copyright (c) 2026 Gathin`. See [`LICENSE`](LICENSE).
- The bundled [Outfit](https://fonts.google.com/specimen/Outfit) typeface is licensed under the **SIL Open Font License 1.1**. See [`launcher/FONT-LICENSE-OFL.txt`](launcher/FONT-LICENSE-OFL.txt).
