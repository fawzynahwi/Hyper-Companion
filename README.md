# Hyper Companion

An LSPosed module and app for control center, status bar and launcher tweaks on HyperOS.

## Features
- Control center tile colors, custom icons and DPI
- Status bar height, clock and icon size, battery size
- Recents bend, volume key shortcuts, settings backup
- AMOLED dark and light themes, accent presets, custom or wallpaper colors
- Collapsible sub-categories, liquid dock, frosted glass (Android 12+)

## Requirements
Root, LSPosed, and Android 8.0 or newer.

## Install
1. Install the APK and allow root access.
2. Enable the module in LSPosed for System Framework, System UI and Launcher.
3. Reboot.

## Build on GitHub
Push this folder to a repository, open **Actions**, run **Build APK**, then download the artifact.

Without signing secrets each build gets a new throwaway key, so you must uninstall before updating. To keep one key, add these repository secrets:

- `KEYSTORE_B64`: your keystore, base64 encoded (`base64 -w0 key.jks`). The key alias can be anything if it is the only one.
- `KEYSTORE_PASS`: its password, also used for the key.
