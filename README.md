# Mawja

**Mawja** is an IPTV player for phones, Android TV / Fire TV, Windows and the web.
It plays your own subscription: **Xtream Codes** (server, username, password) or an **M3U** link / file.

> Mawja is a player only. It does not include or sell any channels or content.

**Download:** https://mawja-tv.netlify.app/download  ·  Android TV (Downloader app) code: `8732120`

## Features
- Home screen with Live TV, Movies, Series, My list, Settings and Account info
- Search inside each section, categories drawer, season picker, continue watching
- Native ExoPlayer on Android (HLS, TS, 4K/HEVC), picture-in-picture, brightness/volume gestures
- TV remote navigation (Leanback launcher, banner)
- Arabic / English, dark / light mode
- Several subscriptions saved on the device
- In-app updates on Android (reads `version.json` from the website)
- Windows app (Electron) with an "Open in VLC" fallback for formats the built-in player can't decode

## Project layout
| Folder | What it is |
|---|---|
| `mawja-web/mawja-web/` | The app itself (`index.html`) + website, download page, `version.json`. This folder is what gets uploaded to Netlify. |
| `mawja-android-v2/mawja-android/` | Android phone + TV app (Capacitor). `native/` holds the ExoPlayer screens and `patch.ps1`. |
| `mawja-desktop/` | Windows app (Electron). |

## Build
**Android / TV (Windows PC):** install Node.js LTS and Android Studio (open it once), then run
`mawja-android-v2/mawja-android/build-apk.bat`. The APK is copied to the website folder.

**Windows:** install Node.js LTS, then run `mawja-desktop/build-exe.bat`.

**Signing:** builds are signed with `mawja-key.jks`, which is **not** in this repository on purpose.
Keep your own copy safe: Android only installs an update over the old app when both are signed with the same key.

## Releasing an update
1. Raise `code` and `name` in `mawja-android-v2/mawja-android/version.json`.
2. Run `build-apk.bat` (it also copies `Mawja.apk` and `version.json` to the website folder).
3. Upload `mawja-web/mawja-web` to Netlify. Installed apps show "update available".

---

# Mawja (بالعربي)

مشغّل IPTV للجوال والشاشات والحاسوب والمتصفح. بيشغّل اشتراكك الخاص (Xtream أو M3U). Mawja مشغّل فقط ولا يوفّر أي محتوى.

- التنزيل: https://mawja-tv.netlify.app/download
- كود الشاشة على Downloader: `8732120`
- مفتاح التوقيع `mawja-key.jks` مش موجود هون عن قصد، لا ترفعه أبداً.

Big Buck Bunny (demo content) © Blender Foundation, CC BY 3.0.
