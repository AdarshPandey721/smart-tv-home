# TV Voice (`com.adarsh.tvvoice`)

A tiny, zero-bloat, on-demand voice command overlay for Android TV / Google TV (tested target: TCL G07, Android 11).

- **No background services**: Runs only when launched (e.g., from a tile or remapped mic button) and exits right after executing your command.
- **Zero external dependencies**: Pure Android SDK, tiny APK, fast cold start.
- **English, Hindi & Hinglish**: Toggle between **`EN`** (`en-IN`) and **`HI`** (`hi-IN`) directly on the floating overlay.
- **Smart, strict routing**: Opens apps dynamically via `PackageManager` with a high fuzzy threshold (`≥ 0.72`). Never guesses a random app when unclear.

## Supported Voice Commands

| Action | Example Commands (EN / Hindi / Hinglish) |
|---|---|
| **Play on SmartTube** | `"play lofi beats"`, `"kesariya chalao"`, `"hanuman chalisa bajao"`, `"smarttube comedy"` |
| **Play on YouTube** | `"youtube news live"`, `"play music on youtube"` |
| **Open any installed app** | `"open netflix"`, `"movie box kholo"`, `"smarttube open"`, `"cx file explorer"`, `"localsend"`, `"safety guard"`, `"usb"` |
| **Volume / Mute** | `"volume up"`, `"awaz badhao"`, `"volume down"`, `"awaz kam"`, `"mute"`, `"chup"`, `"unmute"` |
| **Bluetooth / Accessories** | `"bluetooth"`, `"pair remote"` |
| **Settings / Home** | `"settings"`, `"home"`, `"ghar"` |

## Permissions

- `RECORD_AUDIO` — captures your voice command while the overlay is open.
- `INTERNET` — used by Android's `SpeechRecognizer` for online `en-IN` / `hi-IN` recognition.
- `QUERY_ALL_PACKAGES` — discovers installed TV apps dynamically so newly installed apps work without rebuilding.

## Build & Install

GitHub Actions builds `tv-voice-v1.0.<run>.apk` automatically on every push to `main` (JDK 17, Android SDK 34).

```sh
adb install -r tv-voice-v1.0.<run>.apk
adb shell pm grant com.adarsh.tvvoice android.permission.RECORD_AUDIO
```

Build locally:
```sh
./gradlew assembleDebug
```

## License

MIT License.
