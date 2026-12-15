import type { ShopState } from '../types';
import { hashPin as hashPinPbkdf2, verifyPinFlexible } from './passwordHash.ts';

export async function sha256Hex(bytes: Uint8Array): Promise<string> {
  const copy = new Uint8Array(bytes.byteLength);
  copy.set(bytes);
  const digest = await crypto.subtle.digest('SHA-256', copy.buffer);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

export async function hashPin(pin: string): Promise<string> {
  return hashPinPbkdf2(pin);
}

export { verifyPinFlexible };

export function exportStateAsJson(state: ShopState): void {
  const sanitizedAccounts = (state.accounts ?? []).map((a) => ({
    ...a,
    passwordHash: '',
    pinHash: '',
  }));
  const payload = {
    schemaVersion: 2,
    exportedAt: Date.now(),
    source: 'MR_SHOP_WEB',
    data: {
      ...state,
      accounts: sanitizedAccounts,
    },
  };
  const blob = new Blob([JSON.stringify(payload, null, 2)], { type: 'application/json' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  const stamp = new Date().toISOString().slice(0, 10);
  a.href = url;
  a.download = `mr-shop-backup-${stamp}.json`;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}

export function parsePlainBackupJson(rawText: string): Partial<ShopState> {
  const parsed = JSON.parse(rawText) as Record<string, unknown>;
  const root = (parsed.data && typeof parsed.data === 'object' ? parsed.data : parsed) as Record<string, unknown>;
  return {
    products: Array.isArray(root.products) ? (root.products as ShopState['products']) : undefined,
    customers: Array.isArray(root.customers) ? (root.customers as ShopState['customers']) : undefined,
    suppliers: Array.isArray(root.suppliers) ? (root.suppliers as ShopState['suppliers']) : undefined,
    sales: Array.isArray(root.sales) ? (root.sales as ShopState['sales']) : undefined,
    payments: Array.isArray(root.payments) ? (root.payments as ShopState['payments']) : undefined,
    expenses: Array.isArray(root.expenses) ? (root.expenses as ShopState['expenses']) : undefined,
    stockMovements: Array.isArray(root.stockMovements)
      ? (root.stockMovements as ShopState['stockMovements'])
      : undefined,
    cashBook: Array.isArray(root.cashBook) ? (root.cashBook as ShopState['cashBook']) : undefined,
    tallyPersons: Array.isArray(root.tallyPersons)
      ? (root.tallyPersons as ShopState['tallyPersons']).map((p) => ({
          ...p,
          phone: p.phone ?? '',
          address: p.address ?? '',
          photoData: p.photoData ?? '',
          notes: p.notes ?? '',
        }))
      : undefined,
    tallyEntries: Array.isArray(root.tallyEntries)
      ? (root.tallyEntries as ShopState['tallyEntries'])
      : undefined,
    settings:
      root.settings && typeof root.settings === 'object'
        ? (() => {
            const s = root.settings as Record<string, unknown>;
            return {
              shopName: typeof s.shopName === 'string' ? s.shopName : 'MR Shop Electronics',
              shopPhone: typeof s.shopPhone === 'string' ? s.shopPhone : '',
              shopAddress: typeof s.shopAddress === 'string' ? s.shopAddress : '',
              shopLogoData: typeof s.shopLogoData === 'string' ? s.shopLogoData : '',
              facebookPageUrl: typeof s.facebookPageUrl === 'string' ? s.facebookPageUrl : '',
              invoiceLanguage: s.invoiceLanguage === 'en' ? 'en' : 'bn',
              settingsUpdatedAt: Number(s.settingsUpdatedAt ?? 0),
              language: s.language === 'en' ? 'en' : 'bn',
              appsScriptUrl: '',
              spreadsheetId: '',
              pinEnabled: false,
              pinHash: '',
              operatorName: 'Admin',
              lastCloudSyncAt: 0,
              defaultMinStockThreshold: Number(s.defaultMinStockThreshold ?? 5),
              useGlobalMinStockThreshold: Boolean(s.useGlobalMinStockThreshold),
              notifyLowStock: s.notifyLowStock !== false,
              dismissedLowStockSignature: '',
              shopOwnerUid: '',
              shopOwnerEmail: '',
              shopCode: '',
              cloudMemberRole: '',
              cloudDeviceStatus: 'ACTIVE',
              cloudAccessDocId: '',
              cloudDeviceName: '',
              firebaseConnectedUid: '',
              firebaseConnectedEmail: '',
            };
          })()
        : undefined,
  };
}

function decodeBase64(b64: string): Uint8Array {
  const bin = atob(b64.trim());
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

/**
 * Supports decrypting Android MRSHOP_ENC_V2 backups using an exported MRSHOP_KEY_V1 recovery key.
 */
export async function decryptAndroidBackupEnvelope(
  rawText: string,
  recoveryKeyInput: string
): Promise<Partial<ShopState>> {
  const env = JSON.parse(rawText) as {
    format?: string;
    iv?: string;
    ciphertext?: string;
  };
  if (env.format !== 'MRSHOP_ENC_V2' || !env.iv || !env.ciphertext) {
    throw new Error('Not a valid MRSHOP_ENC_V2 encrypted backup envelope');
  }
  const cleanKeyB64 = recoveryKeyInput.replace('MRSHOP_KEY_V1:', '').trim();
  const keyBytes = decodeBase64(cleanKeyB64);
  const rawKeyBuffer = new Uint8Array(keyBytes.byteLength);
  rawKeyBuffer.set(keyBytes);
  const cryptoKey = await crypto.subtle.importKey('raw', rawKeyBuffer.buffer, 'AES-GCM', false, ['decrypt']);

  const ivBytes = decodeBase64(env.iv);
  const cipherBytes = decodeBase64(env.ciphertext);
  const ivCopy = new Uint8Array(ivBytes.byteLength);
  ivCopy.set(ivBytes);
  const cipherCopy = new Uint8Array(cipherBytes.byteLength);
  cipherCopy.set(cipherBytes);

  const plainBuffer = await crypto.subtle.decrypt(
    { name: 'AES-GCM', iv: ivCopy },
    cryptoKey,
    cipherCopy.buffer
  );
  const plainText = new TextDecoder().decode(plainBuffer);
  return parsePlainBackupJson(plainText);
}
