const path = require('path');
const { app, BrowserWindow, session, shell } = require('electron');
const { startOfflineServer } = require('./server.cjs');

let mainWindow = null;
let offlineServer = null;
let appOrigin = '';

const ALLOWED_AUTH_HOSTS = new Set([
  'accounts.google.com',
  'accounts.youtube.com',
  'apis.google.com',
  'gen-lang-client-0156260113.firebaseapp.com',
]);

function isAllowedAuthUrl(rawUrl) {
  try {
    const u = new URL(rawUrl);
    return (
      u.protocol === 'https:' &&
      (ALLOWED_AUTH_HOSTS.has(u.hostname) ||
        u.hostname.endsWith('.google.com') ||
        u.hostname.endsWith('.firebaseapp.com'))
    );
  } catch {
    return false;
  }
}

const gotSingleInstanceLock = app.requestSingleInstanceLock();
if (!gotSingleInstanceLock) {
  app.quit();
} else {
  app.on('second-instance', () => {
    if (mainWindow) {
      if (mainWindow.isMinimized()) mainWindow.restore();
      mainWindow.focus();
    }
  });
}

async function createMainWindow() {
  const distDir = path.join(__dirname, 'app-dist');
  offlineServer = await startOfflineServer(distDir, 45820);
  appOrigin = offlineServer.url;

  // Allow webcam/microphone for POS QR/barcode scanner on the local offline origin
  session.defaultSession.setPermissionRequestHandler((webContents, permission, callback) => {
    const url = webContents.getURL() || '';
    if (url.startsWith(appOrigin) && (permission === 'media' || permission === 'clipboard-read')) {
      callback(true);
      return;
    }
    callback(false);
  });

  mainWindow = new BrowserWindow({
    width: 1280,
    height: 820,
    minWidth: 900,
    minHeight: 620,
    title: 'MR Shop',
    backgroundColor: '#F6F7FA',
    autoHideMenuBar: true,
    icon: path.join(__dirname, 'build', process.platform === 'win32' ? 'icon.ico' : 'icon.png'),
    webPreferences: {
      preload: path.join(__dirname, 'preload.cjs'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });

  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    if (url.startsWith(appOrigin) || isAllowedAuthUrl(url)) {
      return {
        action: 'allow',
        overrideBrowserWindowOptions: {
          width: 520,
          height: 680,
          autoHideMenuBar: true,
          webPreferences: {
            contextIsolation: true,
            nodeIntegration: false,
            sandbox: true,
          },
        },
      };
    }
    if (url.startsWith('https://') || url.startsWith('http://')) {
      shell.openExternal(url).catch(() => undefined);
    }
    return { action: 'deny' };
  });

  mainWindow.webContents.on('will-navigate', (event, url) => {
    if (!url.startsWith(appOrigin) && !isAllowedAuthUrl(url)) {
      event.preventDefault();
      if (url.startsWith('https://') || url.startsWith('http://')) {
        shell.openExternal(url).catch(() => undefined);
      }
    }
  });

  await mainWindow.loadURL(appOrigin);

  mainWindow.on('closed', () => {
    mainWindow = null;
  });
}

app.whenReady().then(() => {
  if (!gotSingleInstanceLock) return;
  createMainWindow().catch((err) => {
    console.error('Failed to launch MR Shop Desktop:', err);
    app.quit();
  });

  app.on('activate', () => {
    if (BrowserWindow.getAllWindows().length === 0) {
      createMainWindow().catch(() => undefined);
    }
  });
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') {
    app.quit();
  }
});

app.on('before-quit', async () => {
  if (offlineServer) {
    await offlineServer.close().catch(() => undefined);
    offlineServer = null;
  }
});
