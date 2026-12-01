@echo off
chcp 65001 >nul
title Mawja - building the Android app
cd /d "%~dp0"

echo.
echo ==== Mawja: building the Android app (APK) ====
echo.

where node >nul 2>nul || (echo [!] Node.js is not installed. Get the LTS version from https://nodejs.org & goto :err)

rem --- Java: use the JDK that ships with Android Studio ---
if exist "C:\Program Files\Android\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr"
if not defined JAVA_HOME (echo [!] Android Studio not found. Install it from https://developer.android.com/studio and open it once. & goto :err)

rem --- Android SDK (Android Studio puts it here on first start) ---
if not defined ANDROID_HOME set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
if not exist "%ANDROID_HOME%\platforms" (echo [!] Android SDK not found. Open Android Studio once and finish its setup wizard. & goto :err)

rem --- permanent signing key: reuse the key this PC already signed Mawja with, so updates install over the old app ---
if not exist "mawja-key.jks" (
  if exist "%USERPROFILE%\.android\debug.keystore" (
    copy /y "%USERPROFILE%\.android\debug.keystore" "mawja-key.jks" >nul
  ) else (
    "%JAVA_HOME%\bin\keytool.exe" -genkeypair -v -keystore "mawja-key.jks" -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Mawja" || goto :err
  )
)
if not exist "%USERPROFILE%\Documents\Mawja-key-backup" mkdir "%USERPROFILE%\Documents\Mawja-key-backup"
copy /y "mawja-key.jks" "%USERPROFILE%\Documents\Mawja-key-backup\mawja-key.jks" >nul

echo [1/5] Installing packages...
call npm install || goto :err

if not exist android (
  echo [2/5] Creating the Android project...
  call npx cap add android || goto :err
) else (
  echo [2/5] Android project already exists
)

echo [3/5] App icon...
call npx --yes @capacitor/assets generate --android --iconBackgroundColor "#15100d" --splashBackgroundColor "#15100d" || echo     (skipped the icon, the build continues)

echo [4/5] Copying the app into the Android project...
call npx cap sync android || goto :err
> "android\local.properties" echo sdk.dir=%ANDROID_HOME:\=\\%

echo [4b] Native video player...
powershell -NoProfile -ExecutionPolicy Bypass -File "native\patch.ps1" || goto :err

echo [5/5] Building the APK (the first time takes a few minutes)...
pushd android
call gradlew.bat assembleRelease || (popd & goto :err)
popd

copy /y "android\app\build\outputs\apk\release\app-release.apk" "Mawja.apk" >nul || goto :err
rem also put the APK next to the website files, so TVs can download it with Downloader
set "WEB=%~dp0..\..\mawja-web"
if exist "%WEB%\mawja-web\index.html" set "WEB=%WEB%\mawja-web"
if exist "%WEB%\index.html" (
  copy /y "Mawja.apk" "%WEB%\Mawja.apk" >nul
  copy /y "version.json" "%WEB%\version.json" >nul
  echo The APK and version.json were copied to the website folder.
)
echo.
echo ==== Done! ====
echo The app is ready: Mawja.apk
echo Send it to your phone and install it.
explorer /select,"%CD%\Mawja.apk"
pause
exit /b 0

:err
echo.
echo ==== Build stopped. Take a screenshot of this window and send it to Claude. ====
pause
exit /b 1
