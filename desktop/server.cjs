const http = require('http');
const fs = require('fs');
const path = require('path');

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.mjs': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.webmanifest': 'application/manifest+json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.ico': 'image/x-icon',
  '.woff': 'font/woff',
  '.woff2': 'font/woff2',
  '.ttf': 'font/ttf',
};

const ALLOWED_BRIDGE_ORIGINS = new Set([
  'https://mr-shop-sigma.vercel.app',
  'https://gen-lang-client-0156260113.web.app',
  'https://gen-lang-client-0156260113.firebaseapp.com',
]);

function isAllowedOrigin(origin, selfOrigin) {
  if (!origin) return false;
  return origin === selfOrigin || ALLOWED_BRIDGE_ORIGINS.has(origin);
}

function applyCorsHeaders(req, res, selfOrigin) {
  const origin = req.headers.origin;
  if (isAllowedOrigin(origin, selfOrigin)) {
    res.setHeader('Access-Control-Allow-Origin', origin);
    res.setHeader('Vary', 'Origin');
  }
  res.setHeader('Access-Control-Allow-Methods', 'POST, OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type');
  res.setHeader('Access-Control-Allow-Private-Network', 'true');
}

function listenOnPort(server, port, host) {
  return new Promise((resolve, reject) => {
    const onError = (err) => {
      server.off('listening', onListening);
      reject(err);
    };
    const onListening = () => {
      server.off('error', onError);
      resolve();
    };
    server.once('error', onError);
    server.once('listening', onListening);
    server.listen(port, host);
  });
}

function readRawBody(req, maxBytes = 65536) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    req.on('data', (chunk) => {
      total += chunk.length;
      if (total > maxBytes) {
        const err = new Error('Payload too large');
        err.statusCode = 413;
        reject(err);
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => resolve(Buffer.concat(chunks).toString('utf8')));
    req.on('error', reject);
  });
}

async function readJsonBody(req, maxBytes = 65536) {
  const text = await readRawBody(req, maxBytes);
  try {
    return text ? JSON.parse(text) : {};
  } catch {
    const err = new Error('Invalid JSON');
    err.statusCode = 400;
    throw err;
  }
}

async function readFormBody(req, maxBytes = 65536) {
  const text = await readRawBody(req, maxBytes);
  const params = new URLSearchParams(text);
  return Object.fromEntries(params.entries());
}

/**
 * Serves the bundled offline web app over http://localhost:<port> so
 * IndexedDB, localStorage, camera barcode scanning, and system-browser
 * Google Sign-In callback bridge work reliably on Windows desktop.
 */
async function startOfflineServer(rootDir, preferredPort = 45820, options = {}) {
  const resolvedRoot = path.resolve(rootDir);
  const { onDesktopAuthCallback, onDesktopAuthCancel } = options;
  let selfOrigin = '';
  const MAX_CACHE_BYTES = 16 * 1024 * 1024;
  const staticCache = new Map();
  let cachedBytes = 0;

  const server = http.createServer(async (req, res) => {
    try {
      const reqUrl = new URL(req.url || '/', 'http://localhost');

      if (
        req.method === 'OPTIONS' &&
        (reqUrl.pathname === '/__desktop_auth_callback' || reqUrl.pathname === '/__desktop_auth_cancel')
      ) {
        applyCorsHeaders(req, res, selfOrigin);
        res.writeHead(204);
        res.end();
        return;
      }

      // Loopback Google Sign-In completion endpoint used by DesktopAuthBridge in system browser
      if (req.method === 'POST' && reqUrl.pathname === '/__desktop_auth_callback') {
        applyCorsHeaders(req, res, selfOrigin);
        if (typeof onDesktopAuthCallback !== 'function') {
          res.writeHead(404, { 'Content-Type': 'application/json; charset=utf-8' });
          res.end(JSON.stringify({ ok: false, error: 'Auth bridge unavailable' }));
          return;
        }
        const body = await readJsonBody(req);
        const result = await onDesktopAuthCallback(body);
        res.writeHead(result?.ok ? 200 : 400, { 'Content-Type': 'application/json; charset=utf-8' });
        res.end(JSON.stringify(result || { ok: false }));
        return;
      }

      // Form-POST fallback in case strict browser privacy extensions block https->localhost fetch()
      if (req.method === 'POST' && reqUrl.pathname === '/__desktop_auth_form') {
        if (typeof onDesktopAuthCallback !== 'function') {
          res.writeHead(404, { 'Content-Type': 'text/html; charset=utf-8' });
          res.end('<html><body>Auth bridge unavailable</body></html>');
          return;
        }
        const body = await readFormBody(req);
        const result = await onDesktopAuthCallback(body);
        res.writeHead(result?.ok ? 200 : 400, { 'Content-Type': 'text/html; charset=utf-8' });
        res.end(
          result?.ok
            ? '<!doctype html><html><meta charset="utf-8"><body style="font-family:sans-serif;text-align:center;padding:48px;background:#F6F7FA"><h2>সফলভাবে সংযুক্ত হয়েছে!</h2><p>এখন এই ট্যাবটি বন্ধ করে MR Shop ডেস্কটপ অ্যাপে ফিরে যান।</p><script>setTimeout(()=>window.close(),1000)</script></body></html>'
            : '<!doctype html><html><meta charset="utf-8"><body style="font-family:sans-serif;text-align:center;padding:48px"><h2>Auth session expired</h2><p>Please try again from MR Shop Desktop.</p></body></html>'
        );
        return;
      }

      if (req.method === 'POST' && reqUrl.pathname === '/__desktop_auth_cancel') {
        applyCorsHeaders(req, res, selfOrigin);
        if (typeof onDesktopAuthCancel === 'function') {
          const body = await readJsonBody(req).catch(() => ({}));
          await onDesktopAuthCancel(body);
        }
        res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8' });
        res.end(JSON.stringify({ ok: true }));
        return;
      }

      if (req.method !== 'GET' && req.method !== 'HEAD') {
        res.writeHead(405, { 'Content-Type': 'text/plain; charset=utf-8' });
        res.end('Method Not Allowed');
        return;
      }

      let relPath;
      try {
        relPath = decodeURIComponent(reqUrl.pathname || '/');
      } catch {
        res.writeHead(400, { 'Content-Type': 'text/plain; charset=utf-8' });
        res.end('Bad Request');
        return;
      }
      if (relPath === '/') relPath = '/index.html';

      const safePath = path.resolve(resolvedRoot, '.' + relPath);
      if (safePath !== resolvedRoot && !safePath.startsWith(resolvedRoot + path.sep)) {
        res.writeHead(403, { 'Content-Type': 'text/plain; charset=utf-8' });
        res.end('Forbidden');
        return;
      }

      let targetFile = safePath;
      let fileExists = false;
      try {
        const st = await fs.promises.stat(targetFile);
        if (st.isFile()) {
          fileExists = true;
        } else if (st.isDirectory()) {
          const idx = path.join(targetFile, 'index.html');
          const idxStat = await fs.promises.stat(idx).catch(() => null);
          if (idxStat && idxStat.isFile()) {
            targetFile = idx;
            fileExists = true;
          }
        }
      } catch {
        fileExists = false;
      }

      if (!fileExists) {
        const ext = path.extname(relPath);
        if (ext && ext !== '.html') {
          res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
          res.end('Not Found');
          return;
        }
        targetFile = path.join(resolvedRoot, 'index.html');
      }

      const isImmutable = !targetFile.endsWith('index.html') && !targetFile.endsWith('sw.js');
      const cached = isImmutable ? staticCache.get(targetFile) : null;
      let data;
      let mime;
      if (cached) {
        data = cached.data;
        mime = cached.mime;
      } else {
        data = await fs.promises.readFile(targetFile);
        const ext = path.extname(targetFile).toLowerCase();
        mime = MIME_TYPES[ext] || 'application/octet-stream';
        if (isImmutable && cachedBytes + data.length <= MAX_CACHE_BYTES) {
          staticCache.set(targetFile, { data, mime });
          cachedBytes += data.length;
        }
      }

      res.writeHead(200, {
        'Content-Type': mime,
        'Cache-Control': isImmutable ? 'public, max-age=31536000, immutable' : 'no-cache',
      });
      if (req.method === 'HEAD') {
        res.end();
      } else {
        res.end(data);
      }
    } catch (err) {
      const status = err && err.statusCode ? err.statusCode : 500;
      res.writeHead(status, { 'Content-Type': 'text/plain; charset=utf-8' });
      res.end(status === 500 ? 'Internal Server Error' : err.message);
    }
  });

  const host = 'localhost';
  try {
    await listenOnPort(server, preferredPort, host);
  } catch (err) {
    if (preferredPort !== 0 && (err.code === 'EADDRINUSE' || err.code === 'EACCES')) {
      await listenOnPort(server, 0, host);
    } else {
      throw err;
    }
  }

  const addr = server.address();
  const actualPort = typeof addr === 'object' && addr ? addr.port : preferredPort;
  selfOrigin = `http://localhost:${actualPort}`;
  return {
    server,
    port: actualPort,
    url: selfOrigin,
    close: () =>
      new Promise((resolve) => {
        server.close(() => resolve());
      }),
  };
}

module.exports = { startOfflineServer };
