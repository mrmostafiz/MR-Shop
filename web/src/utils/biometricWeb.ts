function base64UrlToUint8Array(base64url: string): Uint8Array {
  const padded = base64url.replace(/-/g, '+').replace(/_/g, '/');
  const padLen = (4 - (padded.length % 4)) % 4;
  const bin = atob(padded + '='.repeat(padLen));
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) {
    bytes[i] = bin.charCodeAt(i);
  }
  return bytes;
}

function arrayBufferToBase64Url(buf: ArrayBuffer): string {
  const bytes = new Uint8Array(buf);
  let bin = '';
  for (let i = 0; i < bytes.length; i++) {
    bin += String.fromCharCode(bytes[i]);
  }
  return btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/g, '');
}

function randomChallenge(): Uint8Array<ArrayBuffer> {
  const buf = new ArrayBuffer(32);
  const arr = new Uint8Array(buf);
  crypto.getRandomValues(arr);
  return arr;
}

export async function isPlatformBiometricSupported(): Promise<boolean> {
  try {
    if (
      typeof window === 'undefined' ||
      !window.isSecureContext ||
      !window.PublicKeyCredential ||
      !navigator.credentials
    ) {
      return false;
    }
    return await PublicKeyCredential.isUserVerifyingPlatformAuthenticatorAvailable();
  } catch {
    return false;
  }
}

export async function registerPlatformBiometric(params: {
  accountUuid: string;
  userDisplayName: string;
  userEmailOrName: string;
}): Promise<string> {
  const supported = await isPlatformBiometricSupported();
  if (!supported) {
    throw new Error('This device does not support platform biometric / Windows Hello authentication');
  }

  const userIdBytes = new TextEncoder().encode(params.accountUuid.slice(0, 64));
  const cred = (await navigator.credentials.create({
    publicKey: {
      challenge: randomChallenge(),
      rp: {
        name: 'MR Shop',
        id: window.location.hostname || 'localhost',
      },
      user: {
        id: userIdBytes,
        name: params.userEmailOrName || params.accountUuid,
        displayName: params.userDisplayName || params.userEmailOrName || 'MR Shop User',
      },
      pubKeyCredParams: [
        { alg: -7, type: 'public-key' },
        { alg: -257, type: 'public-key' },
      ],
      authenticatorSelection: {
        authenticatorAttachment: 'platform',
        userVerification: 'required',
        residentKey: 'preferred',
      },
      timeout: 60000,
    },
  })) as PublicKeyCredential | null;

  if (!cred) {
    throw new Error('Biometric registration was cancelled');
  }
  return arrayBufferToBase64Url(cred.rawId);
}

export async function verifyPlatformBiometric(credentialIdBase64Url: string): Promise<boolean> {
  const supported = await isPlatformBiometricSupported();
  if (!supported || !credentialIdBase64Url) return false;

  const rawId = base64UrlToUint8Array(credentialIdBase64Url);
  const rawIdBuf = new ArrayBuffer(rawId.byteLength);
  new Uint8Array(rawIdBuf).set(rawId);
  const assertion = await navigator.credentials.get({
    publicKey: {
      challenge: randomChallenge(),
      rpId: window.location.hostname || 'localhost',
      allowCredentials: [
        {
          id: rawIdBuf,
          type: 'public-key',
          transports: ['internal'],
        },
      ],
      userVerification: 'required',
      timeout: 60000,
    },
  });

  return Boolean(assertion);
}
