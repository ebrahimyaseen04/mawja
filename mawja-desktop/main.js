// Mawja for Windows: the same app as the website, in its own window.
// The browser's web-security checks are off so IPTV servers that use plain http
// (and send no CORS headers) can be reached, like in the Android app.
const { app, BrowserWindow, shell, ipcMain } = require('electron');
const path = require('path');
const fs = require('fs');
const { spawn } = require('child_process');

// hardware H.265/HEVC decoding (4K channels) where the graphics card supports it
app.commandLine.appendSwitch('enable-features', 'PlatformHEVCDecoderSupport');

// streams the built-in player can't decode are handed to VLC, if it is installed
function findVLC() {
  const roots = [process.env['ProgramFiles'], process.env['ProgramFiles(x86)'], process.env['ProgramW6432'], 'C:\\Program Files', 'C:\\Program Files (x86)'];
  for (const r of roots) {
    if (!r) continue;
    const p = path.join(r, 'VideoLAN', 'VLC', 'vlc.exe');
    if (fs.existsSync(p)) return p;
  }
  return null;
}
ipcMain.handle('mawja:open-vlc', (_e, url, title) => {
  if (!/^(https?|rtmp|rtsp|udp):\/\//i.test(url)) return false;
  const vlc = findVLC();
  if (!vlc) return false;
  const args = [url, '--no-video-title-show'];
  if (title) args.push('--meta-title=' + title.slice(0, 120));
  try { spawn(vlc, args, { detached: true, stdio: 'ignore' }).unref(); return true; } catch (e) { return false; }
});

if (!app.requestSingleInstanceLock()) app.quit();

let win;
function createWindow() {
  win = new BrowserWindow({
    width: 1360,
    height: 840,
    minWidth: 900,
    minHeight: 560,
    backgroundColor: '#15100d',
    title: 'Mawja',
    icon: path.join(__dirname, 'app', 'icon-192.png'),
    autoHideMenuBar: true,
    webPreferences: {
      webSecurity: false,
      allowRunningInsecureContent: true,
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
      preload: path.join(__dirname, 'preload.js')
    }
  });
  win.removeMenu();
  win.loadFile(path.join(__dirname, 'app', 'index.html'));
  // links to other sites open in the normal browser
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (/^https?:/i.test(url)) shell.openExternal(url);
    return { action: 'deny' };
  });
  // F11 = full screen, Ctrl+R = reload
  win.webContents.on('before-input-event', (e, input) => {
    if (input.type !== 'keyDown') return;
    if (input.key === 'F11') { win.setFullScreen(!win.isFullScreen()); e.preventDefault(); }
    if (input.control && input.key.toLowerCase() === 'r') { win.reload(); e.preventDefault(); }
  });
}

app.on('second-instance', () => { if (win) { if (win.isMinimized()) win.restore(); win.focus(); } });
app.whenReady().then(createWindow);
app.on('window-all-closed', () => app.quit());
