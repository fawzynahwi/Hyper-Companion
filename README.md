# Hyper Companion

An LSPosed module and companion app that customises the control center, status bar, recents and volume keys on HyperOS.

## Preview

*Illustrations of the app layout, not device screenshots.*

| Control center | Status bar | Gestures | App |
|:-:|:-:|:-:|:-:|
| <img src="docs/images/control-center.png" width="200" alt="control-center"> | <img src="docs/images/status-bar.png" width="200" alt="status-bar"> | <img src="docs/images/gestures.png" width="200" alt="gestures"> | <img src="docs/images/app.png" width="200" alt="app"> |

## How it works

<img src="docs/images/explain-colors.png" width="800" alt="Tile colors and icons">

<img src="docs/images/explain-status.png" width="800" alt="Status bar sizing">

<img src="docs/images/explain-volume.png" width="800" alt="Volume key actions">

<img src="docs/images/explain-recents.png" width="800" alt="Recents bend">

## Features

### Control center
- **Colors:** tile background and active icon colors.
- **Tile icons:** your own transparent PNGs for Wi-Fi and mobile data, on and off.
- **Panel size:** a separate DPI for the panel.

### Status bar
- **Height:** override the theme's status bar height.
- **Clock:** resize the clock and notification icons, use black icons on light backgrounds, and control the Wi-Fi standard label.
- **Battery:** resize the battery icon and percentage.

### Gestures
- **Recents:** bend cards as you swipe through recent apps.
- **Volume panel:** volume key shortcuts for play/pause, next track, previous track or flashlight, with adjustable long press time. No accessibility service needed.

### App
- AMOLED dark and light themes, accent presets and wallpaper colors.
- Export and import your settings.

## Requirements
A rooted HyperOS phone with LSPosed, on Android 8.0 or newer. The frosted glass bar needs Android 12.

## Setup
1. Install the APK and grant root.
2. In LSPosed, enable the module for **System Framework**, **System UI** and **Launcher**.
3. Reboot.

Use **Apply changes** to restart System UI after editing control center or status bar settings.

## Building
Every push runs the **Build APK** workflow. Download the `HyperCompanion` artifact from the run.

To sign every build with the same key, add the repository secrets `KEYSTORE_B64` (your keystore, base64 encoded, key alias `key`) and `KEYSTORE_PASS`. Without them a temporary debug key is used, and updating may require an uninstall.
