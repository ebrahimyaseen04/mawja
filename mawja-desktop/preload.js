// Mawja for Windows: a tiny, safe bridge from the page to the app (only "open this stream in VLC").
const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('mawjaDesk', {
  openVLC: (url, title) => ipcRenderer.invoke('mawja:open-vlc', String(url || ''), String(title || ''))
});
