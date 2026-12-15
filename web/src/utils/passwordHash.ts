import type { ShopAccount } from '../types';

const PBKDF2_ITERATIONS = 65536;
const KEY_BYTES = 32;

function bytesToBase64(bytes: Uint8Array): string {
  if (typeof Buffer !== 'undefined') {
    return Buffer.from(bytes).toString('base64');
  }
  let bin = '';
  for (let i = 0; i < bytes.length; i++) {
    bin += String.fromCharCode(bytes[i]);
  }
  return btoa(bin);
}

function base64ToBytes(b64: string): Uint8Array {
  if (typeof Buffer !== 'undefined') {
    return new Uint8Array(Buffer.from(b64, 'base64'));
  }
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) {
    out[i] = bin.charCodeAt(i);
  }
  return out;
}

function constantTimeEqual(a: Uint8Array, b: Uint8Array): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) {
    diff |= a[i] ^ b[i];
  }
  return diff === 0;
}

function randomSalt(length = 16): Uint8Array {
  const salt = new Uint8Array(length);
  if (typeof globalThis.crypto !== 'undefined' && typeof globalThis.crypto.getRandomValues === 'function') {
    globalThis.crypto.getRandomValues(salt);
  } else {
    for (let i = 0; i < length; i++) {
      salt[i] = Math.floor(Math.random() * 256);
    }
  }
  return salt;
}

// Pure-JS SHA-256 + HMAC-SHA256 + PBKDF2 fallback when WebCrypto subtle is unavailable (e.g., plain HTTP LAN IP)
const SHA256_K = new Uint32Array([
  0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
  0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
  0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
  0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
  0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
  0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
  0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
  0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2,
]);

function sha256Sync(msg: Uint8Array): Uint8Array {
  const l = msg.length;
  const bitLen = l * 8;
  const paddedLen = Math.ceil((l + 9) / 64) * 64;
  const padded = new Uint8Array(paddedLen);
  padded.set(msg);
  padded[l] = 0x80;
  const view = new DataView(padded.buffer);
  view.setUint32(paddedLen - 8, Math.floor(bitLen / 0x100000000), false);
  view.setUint32(paddedLen - 4, bitLen >>> 0, false);

  let h0 = 0x6a09e667;
  let h1 = 0xbb67ae85;
  let h2 = 0x3c6ef372;
  let h3 = 0xa54ff53a;
  let h4 = 0x510e527f;
  let h5 = 0x9b05688c;
  let h6 = 0x1f83d9ab;
  let h7 = 0x5be0cd19;
  const w = new Uint32Array(64);
  const rotr = (x: number, n: number) => (x >>> n) | (x << (32 - n));

  for (let offset = 0; offset < paddedLen; offset += 64) {
    for (let i = 0; i < 16; i++) w[i] = view.getUint32(offset + i * 4, false);
    for (let i = 16; i < 64; i++) {
      const s0 = rotr(w[i - 15], 7) ^ rotr(w[i - 15], 18) ^ (w[i - 15] >>> 3);
      const s1 = rotr(w[i - 2], 17) ^ rotr(w[i - 2], 19) ^ (w[i - 2] >>> 10);
      w[i] = (w[i - 16] + s0 + w[i - 7] + s1) | 0;
    }
    let a = h0, b = h1, c = h2, d = h3, e = h4, f = h5, g = h6, h = h7;
    for (let i = 0; i < 64; i++) {
      const S1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25);
      const ch = (e & f) ^ (~e & g);
      const temp1 = (h + S1 + ch + SHA256_K[i] + w[i]) | 0;
      const S0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22);
      const maj = (a & b) ^ (a & c) ^ (b & c);
      const temp2 = (S0 + maj) | 0;
      h = g; g = f; f = e; e = (d + temp1) | 0;
      d = c; c = b; b = a; a = (temp1 + temp2) | 0;
    }
    h0 = (h0 + a) | 0; h1 = (h1 + b) | 0; h2 = (h2 + c) | 0; h3 = (h3 + d) | 0;
    h4 = (h4 + e) | 0; h5 = (h5 + f) | 0; h6 = (h6 + g) | 0; h7 = (h7 + h) | 0;
  }

  const out = new Uint8Array(32);
  const ov = new DataView(out.buffer);
  [h0, h1, h2, h3, h4, h5, h6, h7].forEach((val, idx) => ov.setUint32(idx * 4, val >>> 0, false));
  return out;
}

function hmacSha256Sync(key: Uint8Array, data: Uint8Array): Uint8Array {
  const k = key.length > 64 ? sha256Sync(key) : key;
  const oPad = new Uint8Array(64).fill(0x5c);
  const iPad = new Uint8Array(64).fill(0x36);
  for (let i = 0; i < k.length; i++) {
    oPad[i] ^= k[i];
    iPad[i] ^= k[i];
  }
  const inner = new Uint8Array(64 + data.length);
  inner.set(iPad);
  inner.set(data, 64);
  const innerHash = sha256Sync(inner);
  const outer = new Uint8Array(64 + 32);
  outer.set(oPad);
  outer.set(innerHash, 64);
  return sha256Sync(outer);
}

function pbkdf2SyncFallback(password: Uint8Array, salt: Uint8Array, iterations: number): Uint8Array {
  const block = new Uint8Array(salt.length + 4);
  block.set(salt);
  block[salt.length + 3] = 1;
  let u = hmacSha256Sync(password, block);
  const t = new Uint8Array(u);
  for (let i = 1; i < iterations; i++) {
    u = hmacSha256Sync(password, u);
    for (let j = 0; j < KEY_BYTES; j++) {
      t[j] ^= u[j];
    }
  }
  return t;
}

async function derivePbkdf2(password: string, salt: Uint8Array, iterations = PBKDF2_ITERATIONS): Promise<Uint8Array> {
  const pwBytes = new TextEncoder().encode(password);
  const subtle = globalThis.crypto?.subtle;
  if (subtle) {
    try {
      const pwCopy = new Uint8Array(pwBytes.byteLength);
      pwCopy.set(pwBytes);
      const saltCopy = new Uint8Array(salt.byteLength);
      saltCopy.set(salt);
      const baseKey = await subtle.importKey('raw', pwCopy.buffer, 'PBKDF2', false, ['deriveBits']);
      const bits = await subtle.deriveBits(
        { name: 'PBKDF2', salt: saltCopy.buffer, iterations, hash: 'SHA-256' },
        baseKey,
        KEY_BYTES * 8
      );
      return new Uint8Array(bits);
    } catch {
      // Fall through to pure JS PBKDF2
    }
  }
  return pbkdf2SyncFallback(pwBytes, salt, iterations);
}

export async function hashPassword(password: string): Promise<string> {
  const salt = randomSalt(16);
  const hash = await derivePbkdf2(password, salt, PBKDF2_ITERATIONS);
  return `${bytesToBase64(salt)}:${bytesToBase64(hash)}`;
}

export async function verifyPassword(password: string, storedHash: string): Promise<boolean> {
  const parts = storedHash.split(':');
  if (parts.length !== 2 || !parts[0] || !parts[1]) return false;
  try {
    const salt = base64ToBytes(parts[0]);
    const expected = base64ToBytes(parts[1]);
    const actual = await derivePbkdf2(password, salt, PBKDF2_ITERATIONS);
    return constantTimeEqual(expected, actual);
  } catch {
    return false;
  }
}

export async function sha256HexSafe(text: string): Promise<string> {
  const bytes = new TextEncoder().encode(text);
  const subtle = globalThis.crypto?.subtle;
  let digest: Uint8Array;
  if (subtle) {
    const copy = new Uint8Array(bytes.byteLength);
    copy.set(bytes);
    digest = new Uint8Array(await subtle.digest('SHA-256', copy.buffer));
  } else {
    digest = sha256Sync(bytes);
  }
  return Array.from(digest)
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

export function isValidPinFormat(pin: string): boolean {
  return /^\d{6,8}$/.test(String(pin ?? '').trim());
}

export async function hashPin(pin: string): Promise<string> {
  const clean = String(pin ?? '').trim();
  if (!clean) return '';
  return hashPassword(clean);
}

/**
 * Verifies a numeric PIN against PBKDF2 `salt:hash` (Android & v1.9.6 Web parity),
 * legacy Web `mrshop_pin_v1:` SHA-256 hex, or raw 64-char SHA-256 hex.
 */
export async function verifyPinFlexible(pin: string, storedHash: string): Promise<boolean> {
  const cleanPin = String(pin ?? '').trim();
  const cleanHash = String(storedHash ?? '').trim();
  if (!cleanPin || !cleanHash) return false;
  if (cleanHash.includes(':')) {
    return verifyPassword(cleanPin, cleanHash);
  }
  const legacyCandidate = await sha256HexSafe(`mrshop_pin_v1:${cleanPin}`);
  if (legacyCandidate.toLowerCase() === cleanHash.toLowerCase()) {
    return true;
  }
  const rawCandidate = await sha256HexSafe(cleanPin);
  return rawCandidate.toLowerCase() === cleanHash.toLowerCase();
}

export async function createDefaultAdminAccount(): Promise<ShopAccount> {
  const now = Date.now();
  return {
    uuid: 'admin-default-account',
    username: 'admin',
    fullName: 'Shop Administrator',
    role: 'ADMINISTRATOR',
    passwordHash: await hashPassword('ChangeMe123!'),
    pinHash: '',
    mustChangePassword: true,
    isActive: true,
    createdAt: now,
    updatedAt: now,
  };
}
