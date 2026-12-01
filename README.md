# Mawja

**Mawja** is an IPTV player for Android phones, Android TV / Fire TV, Windows and the web.
It plays your own subscription: **Xtream Codes** (server, username, password) or an **M3U** link / file.

> Mawja is a player only. It does not include, sell or link to any channels or content.

**Download:** https://mawja-tv.netlify.app/download  ·  Android TV (Downloader app) code: `8732120`

## Features
- Home screen with Live TV, Movies, Series, My list, Settings and Account info
- Search inside each section, categories drawer, season picker, continue watching
- Native ExoPlayer on Android (HLS, MPEG-TS, 4K/HEVC), picture-in-picture, brightness/volume swipe gestures
- TV remote navigation (Leanback launcher entry and banner)
- Arabic and English interface, dark and light mode
- Several subscriptions saved on the device
- In-app updates on Android (reads `version.json` from the website)
- Windows app (Electron) with an "Open in VLC" fallback for formats the built-in player can't decode

## Project layout
| Folder | Contents |
|---|---|
| `mawja-web/mawja-web/` | The app itself (`index.html`), the website, the download page and `version.json`. This folder is what gets deployed to Netlify. |
| `mawja-android-v2/mawja-android/` | Android phone + TV app (Capacitor). `native/` holds the ExoPlayer screens and `patch.ps1`. |
| `mawja-desktop/` | Windows app (Electron). |

## Building
**Android / TV** (on Windows): install Node.js LTS and Android Studio (open it once so it finishes installing the SDK), then run
`mawja-android-v2/mawja-android/build-apk.bat`. The APK is also copied to the website folder.

**Windows:** install Node.js LTS, then run `mawja-desktop/build-exe.bat`.

**Signing:** builds are signed with `mawja-key.jks`, which is intentionally **not** in this repository.
Keep your own copy somewhere safe: Android only installs an update over the old app when both are signed with the same key.

## Releasing an update
1. Raise `code` and `name` in `mawja-android-v2/mawja-android/version.json`.
2. Run `build-apk.bat` (it copies `Mawja.apk` and `version.json` to the website folder).
3. Deploy `mawja-web/mawja-web` to Netlify. Installed apps then show "update available".

## Credits
Demo content: *Big Buck Bunny* © Blender Foundation, CC BY 3.0.
