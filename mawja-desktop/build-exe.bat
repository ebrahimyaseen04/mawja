@echo off
chcp 65001 >nul
title Mawja - building the Windows app
cd /d "%~dp0"
echo.
echo ==== Mawja: building the Windows app ====
echo.
where node >nul 2>nul || (echo [!] Node.js is not installed. Get the LTS version from https://nodejs.org & goto :err)

echo [1/3] Installing packages (first time downloads Electron, about 100 MB)...
call npm install || goto :err

echo [2/3] Building Mawja-Setup.exe and the portable version...
call npx electron-builder --win nsis portable || goto :err

echo [3/3] Done.
for %%f in ("dist\Mawja-Setup-*.exe") do copy /y "%%f" "Mawja-Setup.exe" >nul
for %%f in ("dist\Mawja-Portable-*.exe") do copy /y "%%f" "Mawja-Portable.exe" >nul
rem also put the installer on the website (download page)
set "WEB=%~dp0..\mawja-web"
if exist "%WEB%\mawja-web\index.html" set "WEB=%WEB%\mawja-web"
if exist "%WEB%\index.html" copy /y "Mawja-Setup.exe" "%WEB%\Mawja-Setup.exe" >nul
echo.
echo ==== Done! ====
echo Mawja-Setup.exe    installs the app with a desktop shortcut
echo Mawja-Portable.exe runs without installing
explorer /select,"%CD%\Mawja-Setup.exe"
pause
exit /b 0

:err
echo.
echo ==== Build stopped. Take a screenshot of this window and send it to Claude. ====
pause
exit /b 1
