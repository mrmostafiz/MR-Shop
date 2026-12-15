import type { ShopAccount, ShopState } from '../types.ts';
import { createDefaultAdminAccount } from '../utils/passwordHash.ts';
import { deserializePermissions } from '../utils/rolePermissions.ts';

const DB_NAME = 'mr_shop_web_db';
const DB_VERSION = 1;
const STORE_NAME = 'state_store';
const STATE_KEY = 'primary_shop_state';

export function createDefaultState(): ShopState {
  const now = Date.now();
  return {
    products: [],
    customers: [
      {
        uuid: 'walkin-default-customer',
        name: 'সাধারণ ক্রেতা (Walk-in)',
        phone: '',
        address: '',
        totalPurchase: 0,
        totalPaid: 0,
        totalDue: 0,
        isDefault: true,
        isActive: true,
        createdAt: now,
        updatedAt: now,
        syncStatus: 'SYNCED',
      },
    ],
    suppliers: [],
    sales: [],
    payments: [],
    expenses: [],
    stockMovements: [],
    cashBook: [],
    tallyPersons: [],
    tallyEntries: [],
    syncQueue: [],
    accounts: [],
    notices: [],
    readNoticeUuids: [],
    settings: {
      shopName: 'MR Shop Electronics',
      shopPhone: '',
      shopAddress: '',
      shopLogoData: '',
      facebookPageUrl: '',
      invoiceLanguage: 'bn',
      settingsUpdatedAt: 0,
      language: 'bn',
      appsScriptUrl: '',
      spreadsheetId: '',
      pinEnabled: false,
      pinHash: '',
      operatorName: 'Admin',
      lastCloudSyncAt: 0,
      defaultMinStockThreshold: 5,
      useGlobalMinStockThreshold: false,
      notifyLowStock: true,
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
      uploadedAuditMonths: [],
      biometricLoginEnabled: false,
    },
  };
}

let cachedDbPromise: Promise<IDBDatabase> | null = null;

function openDatabase(): Promise<IDBDatabase> {
  if (cachedDbPromise) return cachedDbPromise;
  cachedDbPromise = new Promise<IDBDatabase>((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, DB_VERSION);
    req.onupgradeneeded = () => {
      const db = req.result;
      if (!db.objectStoreNames.contains(STORE_NAME)) {
        db.createObjectStore(STORE_NAME);
      }
    };
    req.onsuccess = () => {
      const db = req.result;
      db.onversionchange = () => {
        db.close();
        cachedDbPromise = null;
      };
      db.onclose = () => {
        cachedDbPromise = null;
      };
      resolve(db);
    };
    req.onerror = () => {
      cachedDbPromise = null;
      reject(req.error);
    };
  });
  return cachedDbPromise;
}

async function normalizeAccounts(rawAccounts: unknown): Promise<ShopAccount[]> {
  if (Array.isArray(rawAccounts) && rawAccounts.length > 0) {
    return (rawAccounts as ShopAccount[]).map((acc) => {
      const role =
        acc.role === 'MANAGER' || acc.role === 'CASHIER' ? acc.role : 'ADMINISTRATOR';
      const username = String(acc.username ?? '').trim() || 'admin';
      const inferredEmail =
        String(acc.email ?? '').trim().toLowerCase() ||
        (username.includes('@') ? username.toLowerCase() : '');
      return {
        ...acc,
        username,
        email: inferredEmail || undefined,
        fullName: String(acc.fullName ?? 'Shop Administrator'),
        role,
        permissions: deserializePermissions(acc.permissions, role),
        passwordHash: String(acc.passwordHash ?? ''),
        pinHash: String(acc.pinHash ?? ''),
        biometricCredentialId: acc.biometricCredentialId ? String(acc.biometricCredentialId) : undefined,
        mustChangePassword: Boolean(acc.mustChangePassword),
        isActive: acc.isActive !== false,
        createdAt: Number(acc.createdAt ?? Date.now()),
        updatedAt: Number(acc.updatedAt ?? Date.now()),
      };
    });
  }
  return [await createDefaultAdminAccount()];
}

export function clearBusinessWorkspaceForShopSwitch(prev: ShopState): ShopState {
  const now = Date.now();
  const walkIn =
    prev.customers.find((c) => c.isDefault) ?? {
      uuid: 'walkin-default-customer',
      name: 'সাধারণ ক্রেতা (Walk-in)',
      phone: '',
      address: '',
      totalPurchase: 0,
      totalPaid: 0,
      totalDue: 0,
      isDefault: true,
      isActive: true,
      createdAt: now,
      updatedAt: now,
      syncStatus: 'SYNCED' as const,
    };
  return {
    ...prev,
    products: [],
    customers: [
      {
        ...walkIn,
        totalPurchase: 0,
        totalPaid: 0,
        totalDue: 0,
        updatedAt: now,
        syncStatus: 'SYNCED',
      },
    ],
    suppliers: [],
    sales: [],
    payments: [],
    expenses: [],
    stockMovements: [],
    cashBook: [],
    tallyPersons: [],
    tallyEntries: [],
    syncQueue: [],
    notices: [],
    readNoticeUuids: [],
    settings: {
      ...prev.settings,
      lastCloudSyncAt: 0,
      settingsUpdatedAt: 0,
      dismissedLowStockSignature: '',
    },
  };
}

export async function loadShopState(): Promise<ShopState> {
  try {
    const db = await openDatabase();
    const raw = await new Promise<Partial<ShopState> | undefined>((resolve) => {
      const tx = db.transaction(STORE_NAME, 'readonly');
      const store = tx.objectStore(STORE_NAME);
      const getReq = store.get(STATE_KEY);
      getReq.onsuccess = () => resolve(getReq.result as Partial<ShopState> | undefined);
      getReq.onerror = () => resolve(undefined);
    });

    if (!raw) {
      const def = createDefaultState();
      return { ...def, accounts: [await createDefaultAdminAccount()] };
    }

    const defaults = createDefaultState();
    const accounts = await normalizeAccounts(raw.accounts);
    return {
      products: Array.isArray(raw.products) ? raw.products : defaults.products,
      customers:
        Array.isArray(raw.customers) && raw.customers.length > 0
          ? raw.customers
          : defaults.customers,
      suppliers: Array.isArray(raw.suppliers) ? raw.suppliers : defaults.suppliers,
      sales: Array.isArray(raw.sales) ? raw.sales : defaults.sales,
      payments: Array.isArray(raw.payments) ? raw.payments : defaults.payments,
      expenses: Array.isArray(raw.expenses) ? raw.expenses : defaults.expenses,
      stockMovements: Array.isArray(raw.stockMovements)
        ? raw.stockMovements
        : defaults.stockMovements,
      cashBook: Array.isArray(raw.cashBook) ? raw.cashBook : defaults.cashBook,
      tallyPersons: Array.isArray(raw.tallyPersons)
        ? raw.tallyPersons.map((p) => ({
            ...p,
            phone: p.phone ?? '',
            address: p.address ?? '',
            photoData: p.photoData ?? '',
            notes: p.notes ?? '',
          }))
        : defaults.tallyPersons,
      tallyEntries: Array.isArray(raw.tallyEntries) ? raw.tallyEntries : defaults.tallyEntries,
      syncQueue: Array.isArray(raw.syncQueue) ? raw.syncQueue : defaults.syncQueue,
      accounts,
      notices: Array.isArray(raw.notices) ? raw.notices : defaults.notices,
      readNoticeUuids: Array.isArray(raw.readNoticeUuids)
        ? raw.readNoticeUuids
        : defaults.readNoticeUuids,
      settings: {
        ...defaults.settings,
        ...(raw.settings ?? {}),
        uploadedAuditMonths: Array.isArray(raw.settings?.uploadedAuditMonths)
          ? raw.settings.uploadedAuditMonths
          : defaults.settings.uploadedAuditMonths,
      },
    };
  } catch {
    return { ...createDefaultState(), accounts: [await createDefaultAdminAccount()] };
  }
}

export async function saveShopState(state: ShopState): Promise<void> {
  try {
    const db = await openDatabase();
    await new Promise<void>((resolve, reject) => {
      const tx = db.transaction(STORE_NAME, 'readwrite');
      tx.objectStore(STORE_NAME).put(state, STATE_KEY);
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
    });
  } catch (err) {
    cachedDbPromise = null;
    console.error('Failed to persist state to IndexedDB:', err);
  }
}

export function downloadCsv(filename: string, headers: string[], rows: Array<Array<string | number>>): void {
  const escapeCell = (val: string | number) => {
    const str = String(val ?? '');
    if (/[",\n]/.test(str)) {
      return `"${str.replace(/"/g, '""')}"`;
    }
    return str;
  };
  const csvContent =
    '\uFEFF' +
    [headers.map(escapeCell).join(','), ...rows.map((r) => r.map(escapeCell).join(','))].join('\n');
  const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}
