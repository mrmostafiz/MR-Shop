const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('mrShopDesktop', {
  isDesktop: true,
  platform: process.platform,
  startGoogleAuth: () => ipcRenderer.invoke('desktop-google-auth'),
});
