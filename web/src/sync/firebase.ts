import { initializeApp, getApps } from 'firebase/app';
import {
  getAuth,
  GoogleAuthProvider,
  signInWithPopup,
  signOut as fbSignOut,
  onAuthStateChanged,
  type User,
} from 'firebase/auth';
import {
  getFirestore,
  collection,
  doc,
  getDoc,
  getDocs,
  setDoc,
  updateDoc,
  serverTimestamp,
  orderBy,
  query,
  limit,
} from 'firebase/firestore';
import type { ShopState, SyncQueueEvent } from '../types';
import { sha256Hex } from '../utils/backup';

// Matches /firebase-applet-config.json and /app/src/main/res/values/firebase_applet_config.xml
const FIREBASE_CONFIG = {
  apiKey: 'AIzaSyAcOolaM7F98YksCNW9HRVnucU4n5jB5_0',
  authDomain: 'gen-lang-client-0156260113.firebaseapp.com',
  projectId: 'gen-lang-client-0156260113',
  storageBucket: 'gen-lang-client-0156260113.firebasestorage.app',
  messagingSenderId: '835565562764',
  appId: '1:835565562764:web:6c65105c880334e33fc4a9',
};

const FIRESTORE_DATABASE_ID = 'ai-studio-android-mrshop-d5cff2ab-0bd3-49a3-adee-f2436d326cbc';

const app = getApps().length > 0 ? getApps()[0] : initializeApp(FIREBASE_CONFIG);
export const firebaseAuth = getAuth(app);
export const firestoreDb = getFirestore(app, FIRESTORE_DATABASE_ID);

export function subscribeFirebaseAuth(cb: (user: User | null) => void): () => void {
  return onAuthStateChanged(firebaseAuth, cb);
}

export async function signInWithGoogleWeb(): Promise<User> {
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });
  const cred = await signInWithPopup(firebaseAuth, provider);
  await updateSyncMetaWeb(cred.user.uid, 0, 0, 'CONNECTED').catch(() => undefined);
  return cred.user;
}

export async function signOutFirebaseWeb(): Promise<void> {
  await fbSignOut(firebaseAuth);
}

function sanitizePayload(payloadJson: string): string {
  try {
    const obj = JSON.parse(payloadJson) as Record<string, unknown>;
    delete obj.passwordHash;
    delete obj.pinHash;
    delete obj.password;
    return JSON.stringify(obj).slice(0, 8000);
  } catch {
    return payloadJson.replace(/passwordHash/g, 'redacted').slice(0, 8000);
  }
}

export async function updateSyncMetaWeb(
  uid: string,
  pendingCount: number,
  failedCount: number,
  lastSyncStatus: string
): Promise<void> {
  const ref = doc(firestoreDb, 'users', uid, 'sync_meta', 'primary');
  const snap = await getDoc(ref);
  if (snap.exists()) {
    await updateDoc(ref, {
      deviceName: 'MR Shop Web',
      pendingCount,
      failedCount,
      lastSyncStatus: lastSyncStatus.slice(0, 180),
      appVersion: '1.0-web',
      updatedAt: serverTimestamp(),
    });
  } else {
    await setDoc(ref, {
      userId: uid,
      deviceName: 'MR Shop Web',
      pendingCount,
      failedCount,
      lastSyncStatus: lastSyncStatus.slice(0, 180),
      appVersion: '1.0-web',
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }
}

export async function pushSyncQueueToFirestore(
  events: SyncQueueEvent[]
): Promise<{ acceptedUuids: string[]; error?: string }> {
  const user = firebaseAuth.currentUser;
  if (!user) return { acceptedUuids: [], error: 'Not signed in to Firebase' };
  if (events.length === 0) return { acceptedUuids: [] };

  const accepted: string[] = [];
  for (const ev of events) {
    const docId = (ev.entityUuid || ev.eventUuid).replace(/[^a-zA-Z0-9_-]/g, '_').slice(0, 128);
    const sanitized = sanitizePayload(ev.payloadJson);
    const checksum = await sha256Hex(new TextEncoder().encode(sanitized));
    const docRef = doc(firestoreDb, 'users', user.uid, 'shop_records', docId);
    const snap = await getDoc(docRef);
    if (snap.exists()) {
      await updateDoc(docRef, {
        operation: ev.operation,
        payloadSummary: sanitized,
        checksum,
        sourceDevice: 'Web',
        updatedAt: serverTimestamp(),
      });
    } else {
      await setDoc(docRef, {
        userId: user.uid,
        entityType: ev.entityType,
        entityUuid: ev.entityUuid,
        operation: ev.operation,
        payloadSummary: sanitized,
        checksum,
        sourceDevice: 'Web',
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }
    accepted.push(ev.eventUuid);
  }

  await updateSyncMetaWeb(user.uid, 0, 0, `WEB_SYNCED_${accepted.length}`).catch(() => undefined);
  return { acceptedUuids: accepted };
}

export async function pullShopRecordsFromFirestore(current: ShopState): Promise<{
  merged: ShopState;
  pulledCount: number;
}> {
  const user = firebaseAuth.currentUser;
  if (!user) throw new Error('Sign in with Google first');

  const q = query(
    collection(firestoreDb, 'users', user.uid, 'shop_records'),
    orderBy('updatedAt', 'desc'),
    limit(500)
  );
  const snap = await getDocs(q);

  const productsMap = new Map(current.products.map((p) => [p.uuid, p]));
  const customersMap = new Map(current.customers.map((c) => [c.uuid, c]));
  const suppliersMap = new Map(current.suppliers.map((s) => [s.uuid, s]));
  const expensesMap = new Map(current.expenses.map((e) => [e.uuid, e]));
  const salesMap = new Map(current.sales.map((s) => [s.uuid, s]));

  let count = 0;
  for (const d of snap.docs) {
    const data = d.data();
    const entityType = String(data.entityType || '');
    const op = String(data.operation || 'UPSERT');
    const entityUuid = String(data.entityUuid || d.id);
    let payload: Record<string, unknown> = {};
    try {
      payload = JSON.parse(String(data.payloadSummary || '{}')) as Record<string, unknown>;
    } catch {
      continue;
    }
    count++;

    if (entityType === 'PRODUCTS') {
      if (op === 'DELETE') {
        productsMap.delete(entityUuid);
      } else {
        const existing = productsMap.get(entityUuid);
        const updatedAt = Number(payload.updatedAt ?? Date.now());
        if (!existing || updatedAt >= existing.updatedAt) {
          productsMap.set(entityUuid, {
            uuid: entityUuid,
            name: String(payload.name ?? existing?.name ?? 'Product'),
            sku: String(payload.sku ?? existing?.sku ?? ''),
            barcode: String(payload.barcode ?? existing?.barcode ?? ''),
            category: String(payload.category ?? existing?.category ?? ''),
            brand: String(payload.brand ?? existing?.brand ?? ''),
            modelNumber: String(payload.modelNumber ?? existing?.modelNumber ?? ''),
            purchasePrice: Number(payload.purchasePrice ?? existing?.purchasePrice ?? 0),
            sellingPrice: Number(payload.sellingPrice ?? existing?.sellingPrice ?? 0),
            wholesalePrice: Number(payload.wholesalePrice ?? existing?.wholesalePrice ?? 0),
            currentStock: Number(payload.currentStock ?? existing?.currentStock ?? 0),
            minStockAlert: Number(payload.minStockAlert ?? existing?.minStockAlert ?? 5),
            supplierName: String(payload.supplierName ?? existing?.supplierName ?? ''),
            warrantyPeriod: String(payload.warrantyPeriod ?? existing?.warrantyPeriod ?? ''),
            serialOrImei: String(payload.serialOrImei ?? existing?.serialOrImei ?? ''),
            status: (payload.status === 'INACTIVE' ? 'INACTIVE' : 'ACTIVE'),
            createdAt: existing?.createdAt ?? updatedAt,
            updatedAt,
            syncStatus: 'SYNCED',
          });
        }
      }
    } else if (entityType === 'CUSTOMERS') {
      if (op === 'DELETE') {
        customersMap.delete(entityUuid);
      } else {
        const existing = customersMap.get(entityUuid);
        const updatedAt = Number(payload.updatedAt ?? Date.now());
        if (!existing || updatedAt >= existing.updatedAt) {
          customersMap.set(entityUuid, {
            uuid: entityUuid,
            name: String(payload.name ?? existing?.name ?? 'Customer'),
            phone: String(payload.phone ?? existing?.phone ?? ''),
            address: String(payload.address ?? existing?.address ?? ''),
            totalPurchase: Number(payload.totalPurchase ?? existing?.totalPurchase ?? 0),
            totalPaid: Number(payload.totalPaid ?? existing?.totalPaid ?? 0),
            totalDue: Number(payload.totalDue ?? existing?.totalDue ?? 0),
            isDefault: Boolean(existing?.isDefault ?? false),
            isActive: payload.isActive !== false,
            createdAt: existing?.createdAt ?? updatedAt,
            updatedAt,
            syncStatus: 'SYNCED',
          });
        }
      }
    } else if (entityType === 'SUPPLIERS') {
      if (op === 'DELETE') {
        suppliersMap.delete(entityUuid);
      } else {
        const existing = suppliersMap.get(entityUuid);
        const updatedAt = Number(payload.updatedAt ?? Date.now());
        if (!existing || updatedAt >= existing.updatedAt) {
          suppliersMap.set(entityUuid, {
            uuid: entityUuid,
            name: String(payload.name ?? existing?.name ?? 'Supplier'),
            phone: String(payload.phone ?? existing?.phone ?? ''),
            address: String(payload.address ?? existing?.address ?? ''),
            companyName: String(payload.companyName ?? existing?.companyName ?? ''),
            totalPurchased: Number(payload.totalPurchased ?? existing?.totalPurchased ?? 0),
            totalPaid: Number(payload.totalPaid ?? existing?.totalPaid ?? 0),
            totalDue: Number(payload.totalDue ?? existing?.totalDue ?? 0),
            createdAt: existing?.createdAt ?? updatedAt,
            updatedAt,
            syncStatus: 'SYNCED',
          });
        }
      }
    } else if (entityType === 'EXPENSES') {
      if (op === 'DELETE') {
        expensesMap.delete(entityUuid);
      } else {
        const existing = expensesMap.get(entityUuid);
        const updatedAt = Number(payload.updatedAt ?? Date.now());
        if (!existing || updatedAt >= existing.updatedAt) {
          expensesMap.set(entityUuid, {
            uuid: entityUuid,
            title: String(payload.title ?? existing?.title ?? 'Expense'),
            category: String(payload.category ?? existing?.category ?? 'Other'),
            amount: Number(payload.amount ?? existing?.amount ?? 0),
            expenseDate: Number(payload.expenseDate ?? updatedAt),
            paymentMethod: String(payload.paymentMethod ?? 'CASH'),
            customPaymentMethod: '',
            description: String(payload.description ?? ''),
            userId: String(payload.userId ?? user.uid),
            createdAt: existing?.createdAt ?? updatedAt,
            updatedAt,
            syncStatus: 'SYNCED',
          });
        }
      }
    } else if (entityType === 'SALES') {
      if (op !== 'DELETE') {
        const existing = salesMap.get(entityUuid);
        const updatedAt = Number(payload.updatedAt ?? Date.now());
        if (!existing) {
          salesMap.set(entityUuid, {
            uuid: entityUuid,
            invoiceNumber: String(payload.invoiceNumber ?? `INV-${entityUuid.slice(0, 6)}`),
            customerUuid: String(payload.customerUuid ?? ''),
            customerName: String(payload.customerName ?? 'Walk-in'),
            customerPhone: String(payload.customerPhone ?? ''),
            subtotal: Number(payload.subtotal ?? 0),
            discountAmount: Number(payload.discountAmount ?? 0),
            grandTotal: Number(payload.grandTotal ?? 0),
            paidAmount: Number(payload.paidAmount ?? 0),
            dueAmount: Number(payload.dueAmount ?? 0),
            totalPurchaseCost: Number(payload.totalPurchaseCost ?? 0),
            grossProfit: Number(payload.grossProfit ?? 0),
            paymentMethod: String(payload.paymentMethod ?? 'CASH'),
            customPaymentMethod: '',
            notes: '',
            userId: String(payload.userId ?? user.uid),
            userName: String(payload.userName ?? 'Android'),
            saleDate: Number(payload.saleDate ?? updatedAt),
            createdAt: updatedAt,
            updatedAt,
            items: [],
            syncStatus: 'SYNCED',
          });
        }
      }
    }
  }

  return {
    pulledCount: count,
    merged: {
      ...current,
      products: Array.from(productsMap.values()).sort((a, b) => b.updatedAt - a.updatedAt),
      customers: Array.from(customersMap.values()),
      suppliers: Array.from(suppliersMap.values()),
      expenses: Array.from(expensesMap.values()).sort((a, b) => b.expenseDate - a.expenseDate),
      sales: Array.from(salesMap.values()).sort((a, b) => b.saleDate - a.saleDate),
      settings: {
        ...current.settings,
        lastCloudSyncAt: Date.now(),
      },
    },
  };
}
