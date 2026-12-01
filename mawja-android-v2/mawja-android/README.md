# Mawja for Android (phone + TV)

This folder is a Capacitor project that turns Mawja into a native Android app (APK) for phones, tablets and Android TV / Fire TV.
Unlike the web version, the Android app can play IPTV servers that use plain `http`.

## One-time setup
1. **Node.js** (LTS) from nodejs.org
2. **Android Studio** from developer.android.com/studio (open it once so it finishes downloading the SDK)

## Build (easy way)
Double-click **`build-apk.bat`**. It installs packages, creates the Android project, adds the app icon,
installs the native video player (`native/patch.ps1`), sets the version from `version.json`, signs the app with `mawja-key.jks`
and produces **Mawja.apk** in this folder (also copied to the website folder). The first build takes a few minutes.

## Build (manual)
```
npm install
npx cap add android
npx cap sync android
powershell -ExecutionPolicy Bypass -File native\patch.ps1
cd android && gradlew assembleRelease
```

## What `native/` adds
- `NativePlayerPlugin.java`, `PlayerActivity.java`, `GestureFrame.java`, `UiBits.java`: ExoPlayer (Media3) playback for live TV (inline) and movies/episodes (full screen), picture-in-picture, gestures, settings dialog, in-app update download/install
- `MainActivity.java`: registers the plugin, picture-in-picture and rotation handling
- `patch.ps1`: copies the Java files, edits `AndroidManifest.xml` (TV launcher, banner, PiP, install permission, FileProvider) and `build.gradle` (Media3, version, signing)

## Updating the app after a change
Replace `www/index.html` with the new version, raise the numbers in `version.json`, and run `build-apk.bat` again.

## Notes
- Cleartext `http` is allowed because many IPTV servers use it.
- `CapacitorHttp` is enabled so requests to IPTV servers are not blocked by CORS.
- `tv-manifest-snippet.xml` is kept for reference only; `patch.ps1` already applies it.
- iPhone: a native build needs a Mac and an Apple Developer account. Until then, use the web version (Safari, Add to Home Screen).
