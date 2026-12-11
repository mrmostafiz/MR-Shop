const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const http = require('node:http');
const { startOfflineServer } = require('../server.cjs');

function httpGet(url) {
  return new Promise((resolve, reject) => {
    http.get(url, (res) => {
      const chunks = [];
      res.on('data', (c) => chunks.push(c));
      res.on('end', () => {
        resolve({
          status: res.statusCode,
          headers: res.headers,
          body: Buffer.concat(chunks).toString('utf8'),
        });
      });
    }).on('error', reject);
  });
}

test('serves bundled index.html, assets, SPA routes, and blocks path traversal', async (t) => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'mrshop-desktop-test-'));
  fs.mkdirSync(path.join(tmpDir, 'assets'), { recursive: true });
  fs.writeFileSync(path.join(tmpDir, 'index.html'), '<!doctype html><html><body>MR Shop Offline</body></html>');
  fs.writeFileSync(path.join(tmpDir, 'assets', 'app.js'), 'console.log("mr-shop");');

  const srv = await startOfflineServer(tmpDir, 0);
  t.after(async () => {
    await srv.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  });

  const rootRes = await httpGet(`${srv.url}/`);
  assert.equal(rootRes.status, 200);
  assert.match(rootRes.headers['content-type'], /text\/html/);
  assert.match(rootRes.body, /MR Shop Offline/);

  const assetRes = await httpGet(`${srv.url}/assets/app.js`);
  assert.equal(assetRes.status, 200);
  assert.match(assetRes.headers['content-type'], /application\/javascript/);
  assert.match(assetRes.headers['cache-control'], /immutable/);
  assert.match(assetRes.body, /mr-shop/);

  const cachedAssetRes = await httpGet(`${srv.url}/assets/app.js`);
  assert.equal(cachedAssetRes.status, 200);
  assert.equal(cachedAssetRes.body, assetRes.body);

  const spaRes = await httpGet(`${srv.url}/pos`);
  assert.equal(spaRes.status, 200);
  assert.match(spaRes.body, /MR Shop Offline/);

  const missingAssetRes = await httpGet(`${srv.url}/assets/missing.js`);
  assert.equal(missingAssetRes.status, 404);

  const traversalRes = await httpGet(`${srv.url}/..%2fpackage.json`);
  assert.equal(traversalRes.status, 403);

  const malformedRes = await httpGet(`${srv.url}/%E0%A4%A`);
  assert.equal(malformedRes.status, 400);
});

test('falls back to random port if preferred port is already in use', async (t) => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'mrshop-desktop-port-'));
  fs.writeFileSync(path.join(tmpDir, 'index.html'), '<html>ok</html>');

  const first = await startOfflineServer(tmpDir, 0);
  const second = await startOfflineServer(tmpDir, first.port);
  t.after(async () => {
    await second.close();
    await first.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  });

  assert.notEqual(second.port, first.port);
  const res = await httpGet(`${second.url}/`);
  assert.equal(res.status, 200);
  assert.equal(res.body, '<html>ok</html>');
});

test('handles desktop Google auth callback and cancel endpoints', async (t) => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'mrshop-desktop-auth-'));
  fs.writeFileSync(path.join(tmpDir, 'index.html'), '<html>ok</html>');

  let received = null;
  let cancelled = null;
  const srv = await startOfflineServer(tmpDir, 0, {
    onDesktopAuthCallback: async (body) => {
      received = body;
      return { ok: body.state === 'valid-state' };
    },
    onDesktopAuthCancel: async (body) => {
      cancelled = body;
    },
  });
  t.after(async () => {
    await srv.close();
    fs.rmSync(tmpDir, { recursive: true, force: true });
  });

  const postJson = (pathname, data, extraHeaders = {}) =>
    new Promise((resolve, reject) => {
      const payload = JSON.stringify(data);
      const req = http.request(
        `${srv.url}${pathname}`,
        {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'Content-Length': Buffer.byteLength(payload),
            ...extraHeaders,
          },
        },
        (res) => {
          const chunks = [];
          res.on('data', (c) => chunks.push(c));
          res.on('end', () =>
            resolve({
              status: res.statusCode,
              headers: res.headers,
              body: JSON.parse(Buffer.concat(chunks).toString('utf8')),
            })
          );
        }
      );
      req.on('error', reject);
      req.write(payload);
      req.end();
    });

  const preflight = await new Promise((resolve, reject) => {
    const req = http.request(
      `${srv.url}/__desktop_auth_callback`,
      {
        method: 'OPTIONS',
        headers: {
          Origin: 'https://mr-shop-sigma.vercel.app',
          'Access-Control-Request-Private-Network': 'true',
        },
      },
      (res) => {
        res.resume();
        res.on('end', () => resolve({ status: res.statusCode, headers: res.headers }));
      }
    );
    req.on('error', reject);
    req.end();
  });
  assert.equal(preflight.status, 204);
  assert.equal(preflight.headers['access-control-allow-origin'], 'https://mr-shop-sigma.vercel.app');
  assert.equal(preflight.headers['access-control-allow-private-network'], 'true');

  const okRes = await postJson(
    '/__desktop_auth_callback',
    { state: 'valid-state', idToken: 'tok-123' },
    { Origin: 'https://mr-shop-sigma.vercel.app' }
  );
  assert.equal(okRes.status, 200);
  assert.equal(okRes.body.ok, true);
  assert.equal(okRes.headers['access-control-allow-origin'], 'https://mr-shop-sigma.vercel.app');
  assert.equal(received.idToken, 'tok-123');

  const formRes = await new Promise((resolve, reject) => {
    const payload = 'state=valid-state&idToken=form-tok-456';
    const req = http.request(
      `${srv.url}/__desktop_auth_form`,
      {
        method: 'POST',
        headers: {
          'Content-Type': 'application/x-www-form-urlencoded',
          'Content-Length': Buffer.byteLength(payload),
        },
      },
      (res) => {
        const chunks = [];
        res.on('data', (c) => chunks.push(c));
        res.on('end', () =>
          resolve({ status: res.statusCode, body: Buffer.concat(chunks).toString('utf8') })
        );
      }
    );
    req.on('error', reject);
    req.write(payload);
    req.end();
  });
  assert.equal(formRes.status, 200);
  assert.equal(received.idToken, 'form-tok-456');

  const badRes = await postJson('/__desktop_auth_callback', { state: 'wrong' });
  assert.equal(badRes.status, 400);

  const cancelRes = await postJson('/__desktop_auth_cancel', { state: 'valid-state' });
  assert.equal(cancelRes.status, 200);
  assert.equal(cancelled.state, 'valid-state');
});

