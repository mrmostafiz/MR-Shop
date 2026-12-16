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
import { getWebAppVersion } from './cloudAccessHelpers';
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
      startGoogleAuth?: (options?: { includeDriveScope?: boolean }) => Promise<{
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
const DRIVE_FILE_SCOPE = 'https://www.googleapis.com/auth/drive.file';
const DRIVE_TOKEN_SESSION_KEY = 'mr_shop_drive_oauth_token';

const app = getApps().length > 0 ? getApps()[0] : initializeApp(FIREBASE_CONFIG);
export const firebaseApp = app;
export const firebaseAuth = getAuth(app);
export const firestoreDb = getFirestore(app, FIRESTORE_DATABASE_ID);

// Session cache of document keys (`${ownerUid}::${docId}`) already verified in Firestore
const knownRemoteDocIds = new Set<string>();
let cachedDriveAccessToken: string | null = null;
let cachedDriveAccessTokenAt = 0;

function setDriveAccessToken(token: string | null | undefined) {
  const clean = (token ?? '').trim();
  if (!clean) return;
  cachedDriveAccessToken = clean;
  cachedDriveAccessTokenAt = Date.now();
  try {
    sessionStorage.setItem(
      DRIVE_TOKEN_SESSION_KEY,
      JSON.stringify({ token: clean, at: cachedDriveAccessTokenAt })
    );
  } catch {
    // Ignore storage error
  }
}

export function getCachedGoogleDriveToken(): string | null {
  if (cachedDriveAccessToken && Date.now() - cachedDriveAccessTokenAt < 45 * 60_000) {
    return cachedDriveAccessToken;
  }
  try {
    const raw = sessionStorage.getItem(DRIVE_TOKEN_SESSION_KEY);
    if (raw) {
      const parsed = JSON.parse(raw) as { token?: string; at?: number };
      if (parsed.token && parsed.at && Date.now() - parsed.at < 45 * 60_000) {
        cachedDriveAccessToken = parsed.token;
        cachedDriveAccessTokenAt = parsed.at;
        return parsed.token;
      }
    }
  } catch {
    // Ignore storage error
  }
  return null;
}

export function clearCachedGoogleDriveToken(): void {
  cachedDriveAccessToken = null;
  cachedDriveAccessTokenAt = 0;
  try {
    sessionStorage.removeItem(DRIVE_TOKEN_SESSION_KEY);
  } catch {
    // Ignore
  }
}

export function subscribeFirebaseAuth(cb: (user: User | null) => void): () => void {
  return onAuthStateChanged(firebaseAuth, cb);
}

export async function signInWithGoogleWeb(options?: {
  includeDriveScope?: boolean;
}): Promise<User> {
  if (window.mrShopDesktop?.isDesktop && typeof window.mrShopDesktop.startGoogleAuth === 'function') {
    const tokens = await window.mrShopDesktop.startGoogleAuth({
      includeDriveScope: Boolean(options?.includeDriveScope),
    });
    if (!tokens || (!tokens.idToken && !tokens.accessToken)) {
      throw new Error('Google Sign-In did not return a valid token');
    }
    if (options?.includeDriveScope && tokens.accessToken) {
      setDriveAccessToken(tokens.accessToken);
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
  if (options?.includeDriveScope) {
    provider.addScope(DRIVE_FILE_SCOPE);
  }
  const cred = await signInWithPopup(firebaseAuth, provider);
  if (options?.includeDriveScope) {
    const oauthCred = GoogleAuthProvider.credentialFromResult(cred);
    if (oauthCred?.accessToken) {
      setDriveAccessToken(oauthCred.accessToken);
    }
  }
  knownRemoteDocIds.clear();
  await updateSyncMetaWeb(cred.user.uid, 0, 0, 'CONNECTED').catch(() => undefined);
  return cred.user;
}

export async function requestGoogleDriveTokenWeb(
  promptConsentIfMissing = true
): Promise<string | null> {
  const existing = getCachedGoogleDriveToken();
  if (existing) return existing;
  if (!promptConsentIfMissing) return null;

  if (window.mrShopDesktop?.isDesktop && typeof window.mrShopDesktop.startGoogleAuth === 'function') {
    const tokens = await window.mrShopDesktop.startGoogleAuth({ includeDriveScope: true });
    if (tokens?.accessToken) {
      setDriveAccessToken(tokens.accessToken);
      return tokens.accessToken;
    }
    return null;
  }

  const provider = new GoogleAuthProvider();
  provider.addScope(DRIVE_FILE_SCOPE);
  provider.setCustomParameters({ prompt: 'consent' });
  const cred = await signInWithPopup(firebaseAuth, provider);
  const oauthCred = GoogleAuthProvider.credentialFromResult(cred);
  if (oauthCred?.accessToken) {
    setDriveAccessToken(oauthCred.accessToken);
    return oauthCred.accessToken;
  }
  return null;
}

export async function startGooglePopupForDesktopBridge(includeDriveScope = false): Promise<{
  idToken: string | null;
  accessToken: string | null;
}> {
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: includeDriveScope ? 'consent' : 'select_account' });
  if (includeDriveScope) {
    provider.addScope(DRIVE_FILE_SCOPE);
  }
  const result = await signInWithPopup(firebaseAuth, provider);
  const oauthCred = GoogleAuthProvider.credentialFromResult(result);
  return {
    idToken: oauthCred?.idToken ?? null,
    accessToken: oauthCred?.accessToken ?? null,
  };
}

export async function startGoogleRedirectForDesktopBridge(includeDriveScope = false): Promise<void> {
  const provider = new GoogleAuthProvider();
  provider.setCustomParameters({ prompt: includeDriveScope ? 'consent' : 'select_account' });
  if (includeDriveScope) {
    provider.addScope(DRIVE_FILE_SCOPE);
  }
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
  clearCachedGoogleDriveToken();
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
  ownerUid: string,
  pendingCount: number,
  failedCount: number,
  lastSyncStatus: string
): Promise<void> {
  const user = firebaseAuth.currentUser;
  if (!ownerUid) return;
  const ref = doc(firestoreDb, 'users', ownerUid, 'sync_meta', 'primary');
  const appVersion = getWebAppVersion();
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
      userId: user?.uid || ownerUid,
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
 * in a single Firestore WriteBatch round-trip under the shop owner's UID namespace.
 */
export async function pushSyncQueueToFirestore(
  events: SyncQueueEvent[],
  ownerUidOverride?: string
): Promise<{ acceptedUuids: string[]; error?: string }> {
  const user = firebaseAuth.currentUser;
  if (!user) return { acceptedUuids: [], error: 'Not signed in to Firebase' };
  if (events.length === 0) return { acceptedUuids: [] };

  const targetOwnerUid = (ownerUidOverride ?? '').trim() || user.uid;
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
  const cacheKey = (docId: string) => `${targetOwnerUid}::${docId}`;

  try {
    // Process in chunks well under Firestore's 500-op WriteBatch limit
    for (let i = 0; i < ops.length; i += 200) {
      const chunk = ops.slice(i, i + 200);
      const unknownIds = Array.from(
        new Set(chunk.map((op) => op.docId).filter((id) => !knownRemoteDocIds.has(cacheKey(id))))
      );

      if (unknownIds.length > 0) {
        await Promise.all(
          unknownIds.map(async (id) => {
            const snap = await getDoc(
              doc(firestoreDb, 'users', targetOwnerUid, 'shop_records', id)
            );
            if (snap.exists()) knownRemoteDocIds.add(cacheKey(id));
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
          const docRef = doc(
            firestoreDb,
            'users',
            targetOwnerUid,
            'shop_records',
            item.op.docId
          );
          if (knownRemoteDocIds.has(cacheKey(item.op.docId))) {
            batch.update(docRef, {
              operation: item.op.latest.operation,
              payloadSummary: item.sanitized,
              checksum: item.checksum,
              sourceDevice,
              updatedAt: serverTimestamp(),
            });
          } else {
            batch.set(docRef, {
              userId: targetOwnerUid,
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
          const docRef = doc(
            firestoreDb,
            'users',
            targetOwnerUid,
            'shop_records',
            item.op.docId
          );
          const snap = await getDoc(docRef);
          if (snap.exists()) {
            knownRemoteDocIds.add(cacheKey(item.op.docId));
            await updateDoc(docRef, {
              operation: item.op.latest.operation,
              payloadSummary: item.sanitized,
              checksum: item.checksum,
              sourceDevice,
              updatedAt: serverTimestamp(),
            });
          } else {
            knownRemoteDocIds.delete(cacheKey(item.op.docId));
            await setDoc(docRef, {
              userId: targetOwnerUid,
              entityType: item.op.latest.entityType,
              entityUuid: item.op.latest.entityUuid,
              operation: item.op.latest.operation,
              payloadSummary: item.sanitized,
              checksum: item.checksum,
              sourceDevice,
              createdAt: serverTimestamp(),
              updatedAt: serverTimestamp(),
            });
            knownRemoteDocIds.add(cacheKey(item.op.docId));
          }
        }
      }

      for (const item of prepared) {
        knownRemoteDocIds.add(cacheKey(item.op.docId));
        accepted.push(...item.op.eventUuids);
      }
    }

    await updateSyncMetaWeb(
      targetOwnerUid,
      0,
      0,
      `WEB_SYNCED_${accepted.length}`
    ).catch(() => undefined);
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
export async function fetchShopRecordsFromFirestore(
  sinceMs = 0,
  ownerUidOverride?: string
): Promise<{
  uid: string;
  docs: CloudRecordSnapshot[];
}> {
  const user = firebaseAuth.currentUser;
  if (!user) throw new Error('Sign in with Google first');

  const targetOwnerUid = (ownerUidOverride ?? '').trim() || user.uid;
  const baseCol = collection(firestoreDb, 'users', targetOwnerUid, 'shop_records');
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
    knownRemoteDocIds.add(`${targetOwnerUid}::${d.id}`);
    return { id: d.id, data: d.data() };
  });
  return { uid: targetOwnerUid, docs };
}

/**
 * Incremental catch-up pull: fetches only docs updated after (sinceMs - 60_000) once synced before,
 * or initial up to 500 docs on first connect.
 */
export async function pullShopRecordsFromFirestore(
  current: ShopState,
  sinceMs = 0,
  ownerUidOverride?: string
): Promise<{
  merged: ShopState;
  pulledCount: number;
}> {
  const { uid, docs } = await fetchShopRecordsFromFirestore(sinceMs, ownerUidOverride);
  const { merged, appliedCount } = mergeCloudDocsIntoState(current, docs, uid, (id) =>
    knownRemoteDocIds.add(`${uid}::${id}`)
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
  onError?: (err: Error) => void,
  ownerUidOverride?: string
): () => void {
  const user = firebaseAuth.currentUser;
  if (!user) return () => undefined;

  const targetOwnerUid = (ownerUidOverride ?? '').trim() || user.uid;
  const selfDeviceId = getWebDeviceId();
  const q = query(
    collection(firestoreDb, 'users', targetOwnerUid, 'shop_records'),
    orderBy('updatedAt', 'desc'),
    limit(500)
  );

  return onSnapshot(
    q,
    (snapshot) => {
      const changed: CloudRecordSnapshot[] = [];
      for (const change of snapshot.docChanges()) {
        knownRemoteDocIds.add(`${targetOwnerUid}::${change.doc.id}`);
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
