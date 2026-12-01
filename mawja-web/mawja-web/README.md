# Mawja web version

## Deploy to Netlify
1. Open your site on app.netlify.com.
2. Drag this whole folder onto the page and drop it on **"Upload a new version"**.
3. Netlify publishes it at https://mawja-tv.netlify.app

## Install as an app
- **Android (Chrome):** open the site, menu, "Install app" / "Add to Home screen".
- **iPhone (Safari):** open the site, Share, "Add to Home Screen".

## Note
The site is served over https, so browsers block IPTV servers that only use `http`.
If your provider gives https links, everything works on the web; otherwise use the Android or Windows app.

## Files
- `index.html`: the app
- `download.html`: the download page (`/download`)
- `version.json`: latest Android version, read by the app for in-app updates
- `_redirects`: short links (`/tv` and `/apk` point to `Mawja.apk`)
- `sw.js`, `manifest.webmanifest`, icons: offline shell and "install as app" support
