const crypto = require('crypto');
const path = require('path');
const { app, BrowserWindow, ipcMain, session, shell } = require('electron');
const { startOfflineServer } = require('./server.cjs');

let mainWindow = null;
let offlineServer = null;
let appOrigin = '';

// Clean Electron token from User-Agent so Google/Firebase auth endpoints work cleanly if popup fallback is used
app.userAgentFallback = app.userAgentFallback
  .replace(/\sElectron\/[^\s]+/gi, '')
  .replace(/\smr-shop-desktop\/[^\s]+/gi, '');

const pendingAuthFlows = new Map();

const ALLOWED_AUTH_HOSTS = new Set([
  'accounts.google.com',
  'accounts.youtube.com',
  'apis.google.com',
  'gen-lang-client-0156260113.firebaseapp.com',
]);

function isAllowedAuthUrl(rawUrl) {
  if (!rawUrl || rawUrl === 'about:blank') return true;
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

function focusMainWindow() {
  if (!mainWindow) return;
  if (mainWindow.isMinimized()) mainWindow.restore();
  mainWindow.show();
  mainWindow.focus();
}

const gotSingleInstanceLock = app.requestSingleInstanceLock();
if (!gotSingleInstanceLock) {
  app.quit();
} else {
  app.on('second-instance', () => {
    focusMainWindow();
  });
}

ipcMain.handle('desktop-google-auth', async (_event, options) => {
  if (!appOrigin || !offlineServer) {
    throw new Error('Desktop server is not ready yet');
  }

  // Cancel any stale pending flows before starting a fresh sign-in
  for (const [oldState, entry] of pendingAuthFlows.entries()) {
    clearTimeout(entry.timer);
    pendingAuthFlows.delete(oldState);
    entry.reject(new Error('Replaced by a newer Google Sign-In attempt'));
  }

  const state = crypto.randomBytes(24).toString('hex');
  const authBridgeBase = 'https://mr-shop-sigma.vercel.app';
  const scopeParam = options && options.includeDriveScope ? '&scope=drive' : '';
  const authUrl = `${authBridgeBase}/?desktopAuthState=${encodeURIComponent(state)}&desktopPort=${encodeURIComponent(String(offlineServer.port))}${scopeParam}`;

  return new Promise((resolve, reject) => {
    const timer = setTimeout(() => {
      pendingAuthFlows.delete(state);
      reject(new Error('Google Sign-In timed out. Please try again.'));
    }, 5 * 60 * 1000);

    pendingAuthFlows.set(state, { resolve, reject, timer });

    shell.openExternal(authUrl).catch((err) => {
      clearTimeout(timer);
      pendingAuthFlows.delete(state);
      reject(err);
    });
  });
});

async function ensureOfflineServer() {
  if (offlineServer) return offlineServer;
  const distDir = path.join(__dirname, 'app-dist');
  offlineServer = await startOfflineServer(distDir, 45820, {
    onDesktopAuthCallback: async (body) => {
      const state = typeof body?.state === 'string' ? body.state : '';
      const entry = pendingAuthFlows.get(state);
      if (!entry) {
        return { ok: false, error: 'Invalid or expired desktop auth session' };
      }
      const idToken = typeof body?.idToken === 'string' && body.idToken ? body.idToken : null;
      const accessToken = typeof body?.accessToken === 'string' && body.accessToken ? body.accessToken : null;
      const errMsg = typeof body?.error === 'string' && body.error ? body.error : null;

      clearTimeout(entry.timer);
      pendingAuthFlows.delete(state);

      if (errMsg || (!idToken && !accessToken)) {
        entry.reject(new Error(errMsg || 'Google Sign-In did not return an OAuth credential'));
        focusMainWindow();
        return { ok: false, error: errMsg || 'Missing OAuth credential' };
      }

      entry.resolve({ idToken, accessToken });
      focusMainWindow();
      return { ok: true };
    },
    onDesktopAuthCancel: async (body) => {
      const state = typeof body?.state === 'string' ? body.state : '';
      const entry = pendingAuthFlows.get(state);
      if (entry) {
        clearTimeout(entry.timer);
        pendingAuthFlows.delete(state);
        entry.reject(new Error('Google Sign-In cancelled'));
        focusMainWindow();
      }
    },
  });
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

  return offlineServer;
}

async function createMainWindow() {
  await ensureOfflineServer();

  mainWindow = new BrowserWindow({
    width: 1280,
    height: 820,
    minWidth: 900,
    minHeight: 620,
    show: false,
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

  mainWindow.once('ready-to-show', () => {
    mainWindow?.show();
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
  for (const [state, entry] of pendingAuthFlows.entries()) {
    clearTimeout(entry.timer);
    pendingAuthFlows.delete(state);
    entry.reject(new Error('Application closing'));
  }
  if (offlineServer) {
    await offlineServer.close().catch(() => undefined);
    offlineServer = null;
  }
});
