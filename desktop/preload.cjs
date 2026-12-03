const { contextBridge } = require('electron');

contextBridge.exposeInMainWorld('mrShopDesktop', {
  isDesktop: true,
  platform: process.platform,
});
