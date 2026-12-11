import { initializeApp, getApps } from 'firebase/app';
import {
  getAuth,
  GoogleAuthProvider,
  getRedirectResult,
  signInWithCredential,
  signInWithPopup,
  signInWithRedirect,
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
  writeBatch,
  onSnapshot,
  serverTimestamp,
  orderBy,
  query,
  limit,
  where,
  Timestamp,
} from 'firebase/firestore';
import type { ShopState, SyncQueueEvent } from '../types';
import { sha256Hex } from '../utils/backup';
import {
  decideAutoSync,
  getWebDeviceId,
  mergeCloudDocsIntoState,
  type AutoSyncDecision,
  type AutoSyncDecisionInput,
  type CloudRecordSnapshot,
} from './cloudMerge';

export {
  decideAutoSync,
  getWebDeviceId,
  mergeCloudDocsIntoState,
  type AutoSyncDecision,
  type AutoSyncDecisionInput,
  type CloudRecordSnapshot,
};

declare global {
  interface Window {
    mrShopDesktop?: {
      isDesktop?: boolean;
      platform?: string;
      startGoogleAuth?: () => Promise<{
        idToken?: string | null;
        accessToken?: string | null;
      }>;
    };
  }
}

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
export const firebaseApp = app;
export const firebaseAuth = getAuth(app);
export const firestoreDb = getFirestore(app, FIRESTORE_DATABASE_ID);

// Session cache of document IDs already verified in Firestore, eliminating redundant getDoc() reads
const knownRemoteDocIds = new Set<string>();

export function subscribeFirebaseAuth(cb: (user: User | null) => void): () => void {
  return onAuthStateChanged(firebaseAuth, cb);
}

export async function signInWithGoogleWeb(): Promise<User> {
  if (window.mrShopDesktop?.isDesktop && typeof window.mrShopDesktop.startGoogleAuth === 'function') {
    const tokens = await window.mrShopDesktop.startGoogleAuth();
    if (!tokens || (!tokens.idToken && !tokens.accessToken)) {
      throw new Error('Google Sign-In did not return a valid token');
    }
    const credential = GoogleAuthProvider.credential(
      tokens.idToken ?? null,
      tokens.accessToken ?? null
    );
    const cred = await signInWithCredential(firebaseAuth, credential);
    knownRemoteDocIds.clear();
    await updateSyncMetaWeb(cred.user.uid, 0, 0, 'CONNECTED').catch(() => undefined);
    return cred.user;
  }

  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });
  const cred = await signInWithPopup(firebaseAuth, provider);
  knownRemoteDocIds.clear();
  await updateSyncMetaWeb(cred.user.uid, 0, 0, 'CONNECTED').catch(() => undefined);
  return cred.user;
}

export async function startGooglePopupForDesktopBridge(): Promise<{
  idToken: string | null;
  accessToken: string | null;
}> {
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });
  const result = await signInWithPopup(firebaseAuth, provider);
  const oauthCred = GoogleAuthProvider.credentialFromResult(result);
  return {
    idToken: oauthCred?.idToken ?? null,
    accessToken: oauthCred?.accessToken ?? null,
  };
}

export async function startGoogleRedirectForDesktopBridge(): Promise<void> {
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: 'select_account' });
  await signInWithRedirect(firebaseAuth, provider);
}

export async function consumeGoogleRedirectForDesktopBridge(): Promise<{
  idToken: string | null;
  accessToken: string | null;
} | null> {
  const result = await getRedirectResult(firebaseAuth);
  if (!result) return null;
  const oauthCred = GoogleAuthProvider.credentialFromResult(result);
  return {
    idToken: oauthCred?.idToken ?? null,
    accessToken: oauthCred?.accessToken ?? null,
  };
}

export async function signOutFirebaseWeb(): Promise<void> {
  knownRemoteDocIds.clear();
  await fbSignOut(firebaseAuth);
}

function sanitizePayload(payloadJson: string): string {
  try {
    const obj = JSON.parse(payloadJson) as Record<string, unknown>;
    delete obj.passwordHash;
    delete obj.pinHash;
    delete obj.password;
    return JSON.stringify(obj).slice(0, 28000);
  } catch {
    return payloadJson.replace(/passwordHash/g, 'redacted').slice(0, 28000);
  }
}

function sanitizeDocId(rawId: string): string {
  return rawId.replace(/[^a-zA-Z0-9_-]/g, '_').slice(0, 128) || 'rec';
}

export async function updateSyncMetaWeb(
  uid: string,
  pendingCount: number,
  failedCount: number,
  lastSyncStatus: string
): Promise<void> {
  const ref = doc(firestoreDb, 'users', uid, 'sync_meta', 'primary');
  const appVersion =
    typeof window !== 'undefined' && window.mrShopDesktop?.isDesktop ? '1.9.2-desktop' : '1.9.2-web';
  const snap = await getDoc(ref);
  if (snap.exists()) {
    await updateDoc(ref, {
      deviceName: getWebDeviceId(),
      pendingCount,
      failedCount,
      lastSyncStatus: lastSyncStatus.slice(0, 180),
      appVersion,
      updatedAt: serverTimestamp(),
    });
  } else {
    await setDoc(ref, {
      userId: uid,
      deviceName: getWebDeviceId(),
      pendingCount,
      failedCount,
      lastSyncStatus: lastSyncStatus.slice(0, 180),
      appVersion,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }
}

/**
 * Coalesces pending events by (entityType, entityUuid) so ONLY changed items are pushed
 * in a single Firestore WriteBatch round-trip.
 */
export async function pushSyncQueueToFirestore(
  events: SyncQueueEvent[]
): Promise<{ acceptedUuids: string[]; error?: string }> {
  const user = firebaseAuth.currentUser;
  if (!user) return { acceptedUuids: [], error: 'Not signed in to Firebase' };
  if (events.length === 0) return { acceptedUuids: [] };

  const sourceDevice = getWebDeviceId();

  // Coalesce multiple edits for the same (entityType, entityUuid) into one latest write
  const grouped = new Map<
    string,
    { docId: string; latest: SyncQueueEvent; eventUuids: string[] }
  >();
  for (const ev of events) {
    const rawId = ev.entityUuid || ev.eventUuid;
    const key = `${ev.entityType}::${rawId}`;
    const docId = sanitizeDocId(rawId);
    const cur = grouped.get(key);
    if (!cur) {
      grouped.set(key, { docId, latest: ev, eventUuids: [ev.eventUuid] });
    } else {
      cur.eventUuids.push(ev.eventUuid);
      if (ev.updatedAt >= cur.latest.updatedAt) {
        cur.latest = ev;
      }
    }
  }

  const ops = Array.from(grouped.values());
  const accepted: string[] = [];

  try {
    // Process in chunks well under Firestore's 500-op WriteBatch limit
    for (let i = 0; i < ops.length; i += 200) {
      const chunk = ops.slice(i, i + 200);
      const unknownIds = Array.from(
        new Set(chunk.map((op) => op.docId).filter((id) => !knownRemoteDocIds.has(id)))
      );

      if (unknownIds.length > 0) {
        await Promise.all(
          unknownIds.map(async (id) => {
            const snap = await getDoc(doc(firestoreDb, 'users', user.uid, 'shop_records', id));
            if (snap.exists()) knownRemoteDocIds.add(id);
          })
        );
      }

      const prepared = await Promise.all(
        chunk.map(async (op) => {
          const sanitized = sanitizePayload(op.latest.payloadJson);
          const checksum = await sha256Hex(new TextEncoder().encode(sanitized));
          return { op, sanitized, checksum };
        })
      );

      try {
        const batch = writeBatch(firestoreDb);
        for (const item of prepared) {
          const docRef = doc(firestoreDb, 'users', user.uid, 'shop_records', item.op.docId);
          if (knownRemoteDocIds.has(item.op.docId)) {
            batch.update(docRef, {
              operation: item.op.latest.operation,
              payloadSummary: item.sanitized,
              checksum: item.checksum,
              sourceDevice,
              updatedAt: serverTimestamp(),
            });
          } else {
            batch.set(docRef, {
              userId: user.uid,
              entityType: item.op.latest.entityType,
              entityUuid: item.op.latest.entityUuid,
              operation: item.op.latest.operation,
              payloadSummary: item.sanitized,
              checksum: item.checksum,
              sourceDevice,
              createdAt: serverTimestamp(),
              updatedAt: serverTimestamp(),
            });
          }
        }
        await batch.commit();
      } catch {
        // Fallback: re-check existence individually in case a cached remote doc was removed
        for (const item of prepared) {
          const docRef = doc(firestoreDb, 'users', user.uid, 'shop_records', item.op.docId);
          const snap = await getDoc(docRef);
          if (snap.exists()) {
            knownRemoteDocIds.add(item.op.docId);
            await updateDoc(docRef, {
              operation: item.op.latest.operation,
              payloadSummary: item.sanitized,
              checksum: item.checksum,
              sourceDevice,
              updatedAt: serverTimestamp(),
            });
          } else {
            knownRemoteDocIds.delete(item.op.docId);
            await setDoc(docRef, {
              userId: user.uid,
              entityType: item.op.latest.entityType,
              entityUuid: item.op.latest.entityUuid,
              operation: item.op.latest.operation,
              payloadSummary: item.sanitized,
              checksum: item.checksum,
              sourceDevice,
              createdAt: serverTimestamp(),
              updatedAt: serverTimestamp(),
            });
            knownRemoteDocIds.add(item.op.docId);
          }
        }
      }

      for (const item of prepared) {
        knownRemoteDocIds.add(item.op.docId);
        accepted.push(...item.op.eventUuids);
      }
    }

    await updateSyncMetaWeb(user.uid, 0, 0, `WEB_SYNCED_${accepted.length}`).catch(() => undefined);
    return { acceptedUuids: accepted };
  } catch (err) {
    return {
      acceptedUuids: accepted,
      error: err instanceof Error ? err.message : 'Firestore write failed',
    };
  }
}

/**
 * Fetches incremental (or initial up to 500) shop_records from Firestore without mutating state,
 * so callers can merge atomically inside React's functional setState(prev => ...) without racing
 * against concurrent local edits.
 */
export async function fetchShopRecordsFromFirestore(sinceMs = 0): Promise<{
  uid: string;
  docs: CloudRecordSnapshot[];
}> {
  const user = firebaseAuth.currentUser;
  if (!user) throw new Error('Sign in with Google first');

  const baseCol = collection(firestoreDb, 'users', user.uid, 'shop_records');
  const q =
    sinceMs > 60_000
      ? query(
          baseCol,
          where('updatedAt', '>', Timestamp.fromMillis(sinceMs - 60_000)),
          orderBy('updatedAt', 'asc'),
          limit(500)
        )
      : query(baseCol, orderBy('updatedAt', 'desc'), limit(500));

  const snap = await getDocs(q);
  const docs: CloudRecordSnapshot[] = snap.docs.map((d) => {
    knownRemoteDocIds.add(d.id);
    return { id: d.id, data: d.data() };
  });
  return { uid: user.uid, docs };
}

/**
 * Incremental catch-up pull: fetches only docs updated after (sinceMs - 60_000) once synced before,
 * or initial up to 500 docs on first connect.
 */
export async function pullShopRecordsFromFirestore(
  current: ShopState,
  sinceMs = 0
): Promise<{
  merged: ShopState;
  pulledCount: number;
}> {
  const { uid, docs } = await fetchShopRecordsFromFirestore(sinceMs);
  const { merged, appliedCount } = mergeCloudDocsIntoState(current, docs, uid, (id) =>
    knownRemoteDocIds.add(id)
  );
  if (appliedCount === 0 && sinceMs > 0) {
    return {
      pulledCount: 0,
      merged: current,
    };
  }
  return {
    pulledCount: appliedCount,
    merged: {
      ...merged,
      settings: {
        ...merged.settings,
        lastCloudSyncAt: Date.now(),
      },
    },
  };
}

/**
 * Real-time Firestore delta listener via docChanges().
 * Streams ONLY added or modified remote records (< 1s latency) while skipping self-echoes.
 */
export function subscribeShopRecordsDelta(
  onDelta: (docs: CloudRecordSnapshot[]) => void,
  onError?: (err: Error) => void
): () => void {
  const user = firebaseAuth.currentUser;
  if (!user) return () => undefined;

  const selfDeviceId = getWebDeviceId();
  const q = query(
    collection(firestoreDb, 'users', user.uid, 'shop_records'),
    orderBy('updatedAt', 'desc'),
    limit(500)
  );

  return onSnapshot(
    q,
    (snapshot) => {
      const changed: CloudRecordSnapshot[] = [];
      for (const change of snapshot.docChanges()) {
        knownRemoteDocIds.add(change.doc.id);
        if (change.type === 'removed') continue;
        if (change.doc.metadata.hasPendingWrites) continue;
        const data = change.doc.data();
        if (String(data.sourceDevice ?? '') === selfDeviceId) continue;
        changed.push({ id: change.doc.id, data });
      }
      if (changed.length > 0) {
        onDelta(changed);
      }
    },
    (err) => {
      onError?.(err);
    }
  );
}
