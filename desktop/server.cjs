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

/**
 * Serves the bundled offline web app over http://localhost:<port> so
 * IndexedDB, localStorage, camera barcode scanning, and optional online
 * Firebase Google Sign-In work reliably without needing internet access.
 */
async function startOfflineServer(rootDir, preferredPort = 45820) {
  const resolvedRoot = path.resolve(rootDir);

  const server = http.createServer(async (req, res) => {
    if (req.method !== 'GET' && req.method !== 'HEAD') {
      res.writeHead(405, { 'Content-Type': 'text/plain; charset=utf-8' });
      res.end('Method Not Allowed');
      return;
    }

    try {
      const reqUrl = new URL(req.url || '/', 'http://localhost');
      let relPath = decodeURIComponent(reqUrl.pathname || '/');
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
        // SPA fallback for client routes; return 404 only for missing explicit asset files
        const ext = path.extname(relPath);
        if (ext && ext !== '.html') {
          res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
          res.end('Not Found');
          return;
        }
        targetFile = path.join(resolvedRoot, 'index.html');
      }

      const data = await fs.promises.readFile(targetFile);
      const ext = path.extname(targetFile).toLowerCase();
      const mime = MIME_TYPES[ext] || 'application/octet-stream';

      res.writeHead(200, {
        'Content-Type': mime,
        'Cache-Control': targetFile.endsWith('index.html') || targetFile.endsWith('sw.js')
          ? 'no-cache'
          : 'public, max-age=31536000, immutable',
      });
      if (req.method === 'HEAD') {
        res.end();
      } else {
        res.end(data);
      }
    } catch {
      res.writeHead(500, { 'Content-Type': 'text/plain; charset=utf-8' });
      res.end('Internal Server Error');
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
  return {
    server,
    port: actualPort,
    url: `http://localhost:${actualPort}`,
    close: () =>
      new Promise((resolve) => {
        server.close(() => resolve());
      }),
  };
}

module.exports = { startOfflineServer };
