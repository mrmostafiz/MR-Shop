const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('mrShopDesktop', {
  isDesktop: true,
  platform: process.platform,
  startGoogleAuth: (options) => ipcRenderer.invoke('desktop-google-auth', options),
});
