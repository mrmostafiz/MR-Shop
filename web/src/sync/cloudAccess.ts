import {
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  limit,
  onSnapshot,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
  type Unsubscribe,
} from 'firebase/firestore';
import type {
  AppPermissionKey,
  CloudRole,
  DeviceRegistrationCloud,
  ShopAccessInviteCloud,
  ShopNoticeCloud,
  ShopProfileIndexCloud,
} from '../types';
import { serializePermissions } from '../utils/rolePermissions';
import {
  computeAccessDocId,
  getDefaultWebDeviceName,
  getWebAppVersion,
  getWebPlatform,
  shopCodeForOwner,
} from './cloudAccessHelpers';
import { getWebDeviceId } from './cloudMerge';
import { firebaseAuth, firestoreDb } from './firebase';

export type WebGoogleShopResolution =
  | {
      type: 'CONNECTED_OWNER';
      ownerUid: string;
      ownerEmail: string;
      shopCode: string;
      deviceStatus: string;
      deviceName: string;
    }
  | {
      type: 'CONNECTED_STAFF';
      invite: ShopAccessInviteCloud;
      shopCode: string;
      deviceStatus: string;
      deviceName: string;
    }
  | {
      type: 'PENDING_APPROVAL';
      invite: ShopAccessInviteCloud;
    }
  | {
      type: 'BLOCKED_OR_REVOKED';
      reason: string;
      status: string;
      ownerUid: string;
      accessDocId: string;
    }
  | {
      type: 'NEEDS_SHOP_SELECTION';
      uid: string;
      email: string;
      displayName: string;
    };

export interface LiveMemberAccessSnapshot {
  deviceStatus: string;
  deviceName: string;
  staffStatus: string;
  role: string;
  permissions: string;
  pinHash: string;
  isRevokedOrRemoved: boolean;
}

function normalizeCloudRole(rawRole: string): CloudRole {
  const upper = String(rawRole ?? '').trim().toUpperCase();
  if (upper === 'ADMINISTRATOR') return 'ADMINISTRATOR';
  if (upper === 'MANAGER' || upper === 'ACCOUNTANT') return 'MANAGER';
  return 'SALES_STAFF';
}

function inferPlatformFromDeviceId(deviceId: string, existingPlatform?: string): 'ANDROID' | 'WEB' | 'DESKTOP' {
  if (existingPlatform === 'ANDROID' || existingPlatform === 'WEB' || existingPlatform === 'DESKTOP') {
    return existingPlatform;
  }
  if (deviceId.startsWith('Desktop_')) return 'DESKTOP';
  if (deviceId.startsWith('Web_')) return 'WEB';
  return 'ANDROID';
}

function readTimestampMs(raw: unknown): number {
  if (raw && typeof (raw as { toMillis?: unknown }).toMillis === 'function') {
    return (raw as { toMillis: () => number }).toMillis();
  }
  return 0;
}

function docToInvite(id: string, data: Record<string, unknown>): ShopAccessInviteCloud {
  return {
    id,
    ownerUid: String(data.ownerUid ?? ''),
    ownerEmail: String(data.ownerEmail ?? ''),
    shopName: String(data.shopName ?? ''),
    staffEmail: String(data.staffEmail ?? ''),
    staffUid: String(data.staffUid ?? ''),
    staffName: String(data.staffName ?? ''),
    role: String(data.role ?? 'SALES_STAFF'),
    permissions: String(data.permissions ?? ''),
    status: String(data.status ?? 'PENDING'),
    requestedDeviceId: String(data.requestedDeviceId ?? ''),
    requestedDeviceName: String(data.requestedDeviceName ?? ''),
    requestedPlatform: String(data.requestedPlatform ?? ''),
    pinHash: String(data.pinHash ?? ''),
    updatedAtMs: readTimestampMs(data.updatedAt),
  };
}

function docToDevice(id: string, data: Record<string, unknown>): DeviceRegistrationCloud {
  return {
    id,
    ownerUid: String(data.ownerUid ?? ''),
    deviceId: String(data.deviceId ?? id),
    deviceName: String(data.deviceName ?? id),
    platform: String(data.platform ?? 'WEB'),
    userUid: String(data.userUid ?? ''),
    userEmail: String(data.userEmail ?? ''),
    userName: String(data.userName ?? ''),
    role: String(data.role ?? 'SALES_STAFF'),
    appVersion: String(data.appVersion ?? ''),
    status: String(data.status ?? 'ACTIVE'),
    lastActiveAtMs: readTimestampMs(data.lastActiveAt),
  };
}

export async function ensureOwnerShopProfileIndexWeb(
  ownerUid: string,
  ownerEmail: string,
  shopName: string
): Promise<ShopProfileIndexCloud> {
  const cleanShop = shopName.trim().slice(0, 120) || 'MR Shop Electronics';
  const cleanEmail = ownerEmail.trim().slice(0, 250);
  const code = shopCodeForOwner(ownerUid);
  const docRef = doc(firestoreDb, 'shop_profiles_index', ownerUid);
  const snap = await getDoc(docRef).catch(() => null);
  if (snap && snap.exists()) {
    const existingCode = String(snap.data()?.shopCode ?? '').trim() || code;
    await updateDoc(docRef, {
      ownerEmail: cleanEmail,
      ownerEmailLower: cleanEmail.toLowerCase(),
      shopCode: existingCode,
      shopName: cleanShop,
      updatedAt: serverTimestamp(),
    });
    return {
      id: ownerUid,
      ownerUid,
      ownerEmail: cleanEmail,
      ownerEmailLower: cleanEmail.toLowerCase(),
      shopCode: existingCode,
      shopName: cleanShop,
    };
  }
  await setDoc(docRef, {
    ownerUid,
    ownerEmail: cleanEmail,
    ownerEmailLower: cleanEmail.toLowerCase(),
    shopCode: code,
    shopName: cleanShop,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  return {
    id: ownerUid,
    ownerUid,
    ownerEmail: cleanEmail,
    ownerEmailLower: cleanEmail.toLowerCase(),
    shopCode: code,
    shopName: cleanShop,
  };
}

export async function registerOrUpdateWebDevice(params: {
  ownerUid: string;
  userUid: string;
  userEmail: string;
  userName: string;
  role: string;
  customDeviceName?: string;
}): Promise<DeviceRegistrationCloud> {
  const deviceId = getWebDeviceId();
  const label = (params.customDeviceName ?? '').trim().slice(0, 120) || getDefaultWebDeviceName();
  const normalizedRole = normalizeCloudRole(params.role);
  const appVersion = getWebAppVersion().slice(0, 60);
  const platform = getWebPlatform();

  const docRef = doc(firestoreDb, 'users', params.ownerUid, 'devices', deviceId);
  const existing = await getDoc(docRef).catch(() => null);
  if (existing && existing.exists()) {
    const remote = docToDevice(deviceId, existing.data());
    const remoteStatus = remote.status || 'ACTIVE';
    if (remoteStatus === 'BLOCKED' || remoteStatus === 'REVOKED') {
      return remote;
    }
    const finalName = remote.deviceName.trim() || label;
    const isOwner = params.ownerUid === params.userUid;
    if (isOwner) {
      await updateDoc(docRef, {
        deviceName: finalName,
        userUid: params.userUid,
        userEmail: params.userEmail.trim().slice(0, 250),
        userName: params.userName.trim().slice(0, 120),
        role: normalizedRole,
        appVersion,
        status: 'ACTIVE',
        lastActiveAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    } else {
      await updateDoc(docRef, {
        deviceName: finalName,
        userEmail: params.userEmail.trim().slice(0, 250),
        userName: params.userName.trim().slice(0, 120),
        role: normalizedRole,
        appVersion,
        lastActiveAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }
    return {
      ...remote,
      deviceName: finalName,
      userEmail: params.userEmail.trim(),
      userName: params.userName.trim(),
      role: normalizedRole,
      appVersion,
      status: isOwner ? 'ACTIVE' : remoteStatus,
      lastActiveAtMs: Date.now(),
    };
  }

  await setDoc(docRef, {
    ownerUid: params.ownerUid,
    deviceId,
    deviceName: label,
    platform,
    userUid: params.userUid,
    userEmail: params.userEmail.trim().slice(0, 250),
    userName: params.userName.trim().slice(0, 120),
    role: normalizedRole,
    appVersion,
    status: 'ACTIVE',
    lastActiveAt: serverTimestamp(),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
  return {
    id: deviceId,
    ownerUid: params.ownerUid,
    deviceId,
    deviceName: label,
    platform,
    userUid: params.userUid,
    userEmail: params.userEmail.trim(),
    userName: params.userName.trim(),
    role: normalizedRole,
    appVersion,
    status: 'ACTIVE',
    lastActiveAtMs: Date.now(),
  };
}

export async function resolveGoogleShopMembershipWeb(params: {
  localShopName: string;
  preferOwnShop?: boolean;
  customDeviceName?: string;
}): Promise<WebGoogleShopResolution> {
  const fbUser = firebaseAuth.currentUser;
  if (!fbUser) {
    throw new Error('Not signed in to Google');
  }
  const uid = fbUser.uid;
  const email = (fbUser.email ?? '').trim();
  const emailLower = email.toLowerCase();
  const displayName =
    (fbUser.displayName ?? '').trim() || email.split('@')[0] || 'Member';
  const deviceId = getWebDeviceId();
  const deviceLabel = (params.customDeviceName ?? '').trim() || getDefaultWebDeviceName();
  const platform = getWebPlatform();

  // 1. Check staff invites/requests for this verified email or UID
  const invites: ShopAccessInviteCloud[] = [];
  if (emailLower) {
    const byEmail = await getDocs(
      query(collection(firestoreDb, 'shop_access_directory'), where('staffEmail', '==', emailLower))
    ).catch(() => null);
    byEmail?.docs.forEach((d) => invites.push(docToInvite(d.id, d.data())));
  }
  if (invites.length === 0) {
    const byUid = await getDocs(
      query(collection(firestoreDb, 'shop_access_directory'), where('staffUid', '==', uid))
    ).catch(() => null);
    byUid?.docs.forEach((d) => invites.push(docToInvite(d.id, d.data())));
  }

  const externalInvites = invites.filter((inv) => inv.ownerUid && inv.ownerUid !== uid);
  const activeInvite = externalInvites.find((inv) => inv.status === 'ACTIVE');
  if (activeInvite) {
    const accessDocId =
      activeInvite.id || (await computeAccessDocId(activeInvite.ownerUid, emailLower));
    const resolvedStaffName = (activeInvite.staffName || displayName).slice(0, 120);

    await updateDoc(doc(firestoreDb, 'shop_access_directory', accessDocId), {
      staffUid: uid,
      staffName: resolvedStaffName,
      requestedDeviceId: deviceId,
      requestedDeviceName: deviceLabel.slice(0, 120),
      requestedPlatform: platform,
      updatedAt: serverTimestamp(),
    });

    const invPinHash = String(activeInvite.pinHash ?? '').trim();
    const invUpdatedMs = activeInvite.updatedAtMs ?? 0;
    const aclRef = doc(firestoreDb, 'users', activeInvite.ownerUid, 'staff_uids', uid);
    const existingAcl = await getDoc(aclRef).catch(() => null);
    let effectivePinHash = invPinHash;
    if (existingAcl && existingAcl.exists()) {
      const aclData = existingAcl.data() ?? {};
      const aclStatus = String(aclData.status ?? '');
      if (aclStatus === 'BLOCKED' || aclStatus === 'REVOKED') {
        return {
          type: 'BLOCKED_OR_REVOKED',
          reason: `Admin has ${aclStatus} your staff access`,
          status: aclStatus,
          ownerUid: activeInvite.ownerUid,
          accessDocId,
        };
      }
      const aclPinHash = String(aclData.pinHash ?? '').trim();
      const aclUpdatedMs = readTimestampMs(aclData.updatedAt);
      const useInvitePin = Boolean(invPinHash && (!aclPinHash || invUpdatedMs >= aclUpdatedMs));
      effectivePinHash = useInvitePin ? invPinHash : aclPinHash;
      await updateDoc(aclRef, {
        staffName: resolvedStaffName,
        role: activeInvite.role,
        permissions: activeInvite.permissions,
        status: 'ACTIVE',
        ...(useInvitePin ? { pinHash: invPinHash } : {}),
        updatedAt: serverTimestamp(),
      });
    } else {
      await setDoc(aclRef, {
        ownerUid: activeInvite.ownerUid,
        staffUid: uid,
        staffEmail: emailLower,
        staffName: resolvedStaffName,
        accessDocId,
        role: activeInvite.role,
        permissions: activeInvite.permissions,
        status: 'ACTIVE',
        ...(invPinHash ? { pinHash: invPinHash } : {}),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }

    const devRes = await registerOrUpdateWebDevice({
      ownerUid: activeInvite.ownerUid,
      userUid: uid,
      userEmail: email,
      userName: resolvedStaffName,
      role: activeInvite.role,
      customDeviceName: deviceLabel,
    });
    if (devRes.status === 'BLOCKED' || devRes.status === 'REVOKED') {
      return {
        type: 'BLOCKED_OR_REVOKED',
        reason: `This device (${devRes.deviceName}) is ${devRes.status} by Admin`,
        status: devRes.status,
        ownerUid: activeInvite.ownerUid,
        accessDocId,
      };
    }

    return {
      type: 'CONNECTED_STAFF',
      invite: {
        ...activeInvite,
        id: accessDocId,
        staffUid: uid,
        staffName: resolvedStaffName,
        pinHash: effectivePinHash,
      },
      shopCode: shopCodeForOwner(activeInvite.ownerUid),
      deviceStatus: devRes.status,
      deviceName: devRes.deviceName,
    };
  }

  const pendingInvite = externalInvites.find((inv) => inv.status === 'PENDING');
  if (pendingInvite) {
    return { type: 'PENDING_APPROVAL', invite: pendingInvite };
  }

  const blockedInvite = externalInvites.find(
    (inv) => inv.status === 'BLOCKED' || inv.status === 'REVOKED'
  );
  if (blockedInvite && !params.preferOwnShop) {
    return {
      type: 'BLOCKED_OR_REVOKED',
      reason: `Access to ${blockedInvite.shopName || blockedInvite.ownerEmail} is ${blockedInvite.status}`,
      status: blockedInvite.status,
      ownerUid: blockedInvite.ownerUid,
      accessDocId: blockedInvite.id,
    };
  }

  // 2. Check if this Google user already owns a cloud shop
  const existingProfile = await getDoc(doc(firestoreDb, 'shop_profiles_index', uid)).catch(
    () => null
  );
  let hasOwnRecords = Boolean(existingProfile && existingProfile.exists());
  if (!hasOwnRecords) {
    const recCheck = await getDocs(
      query(collection(firestoreDb, 'users', uid, 'shop_records'), limit(1))
    ).catch(() => null);
    hasOwnRecords = Boolean(recCheck && !recCheck.empty);
  }

  if (hasOwnRecords || params.preferOwnShop) {
    const index = await ensureOwnerShopProfileIndexWeb(uid, email, params.localShopName);
    const devRes = await registerOrUpdateWebDevice({
      ownerUid: uid,
      userUid: uid,
      userEmail: email,
      userName: displayName,
      role: 'ADMINISTRATOR',
      customDeviceName: deviceLabel,
    });
    if (devRes.status === 'BLOCKED' || devRes.status === 'REVOKED') {
      return {
        type: 'BLOCKED_OR_REVOKED',
        reason: `This device (${devRes.deviceName}) is ${devRes.status} by Admin`,
        status: devRes.status,
        ownerUid: uid,
        accessDocId: '',
      };
    }
    return {
      type: 'CONNECTED_OWNER',
      ownerUid: uid,
      ownerEmail: email,
      shopCode: index.shopCode,
      deviceStatus: devRes.status,
      deviceName: devRes.deviceName,
    };
  }

  // 3. Fresh Gmail with no existing shop and no invite yet
  return {
    type: 'NEEDS_SHOP_SELECTION',
    uid,
    email,
    displayName,
  };
}

export async function lookupShopByEmailOrCodeWeb(
  queryText: string
): Promise<ShopProfileIndexCloud | null> {
  const clean = queryText.trim();
  if (!clean) return null;
  const col = collection(firestoreDb, 'shop_profiles_index');
  const q = clean.includes('@')
    ? query(col, where('ownerEmailLower', '==', clean.toLowerCase()), limit(1))
    : query(col, where('shopCode', '==', clean.toUpperCase()), limit(1));
  const snap = await getDocs(q);
  const first = snap.docs[0];
  if (first) {
    const d = first.data();
    return {
      id: first.id,
      ownerUid: String(d.ownerUid ?? first.id),
      ownerEmail: String(d.ownerEmail ?? ''),
      ownerEmailLower: String(d.ownerEmailLower ?? ''),
      shopCode: String(d.shopCode ?? ''),
      shopName: String(d.shopName ?? ''),
    };
  }
  const byDoc = await getDoc(doc(col, clean)).catch(() => null);
  if (byDoc && byDoc.exists()) {
    const d = byDoc.data();
    return {
      id: byDoc.id,
      ownerUid: String(d.ownerUid ?? byDoc.id),
      ownerEmail: String(d.ownerEmail ?? ''),
      ownerEmailLower: String(d.ownerEmailLower ?? ''),
      shopCode: String(d.shopCode ?? ''),
      shopName: String(d.shopName ?? ''),
    };
  }
  return null;
}

export async function sendStaffJoinRequestWeb(params: {
  targetShop: ShopProfileIndexCloud;
  requestedRole: 'MANAGER' | 'SALES_STAFF';
  staffName?: string;
  customDeviceName?: string;
}): Promise<ShopAccessInviteCloud> {
  const fbUser = firebaseAuth.currentUser;
  if (!fbUser) throw new Error('Not signed in to Google');
  const emailLower = (fbUser.email ?? '').trim().toLowerCase();
  if (!emailLower) throw new Error('Verified Gmail address is required');
  if (params.targetShop.ownerUid === fbUser.uid) {
    throw new Error('Cannot send a staff request to your own shop');
  }

  const roleEnum: CloudRole = params.requestedRole === 'MANAGER' ? 'MANAGER' : 'SALES_STAFF';
  const perms = serializePermissions(
    roleEnum === 'MANAGER'
      ? [
          'MANAGE_PRODUCTS',
          'VIEW_PRODUCTS',
          'MANAGE_STOCK',
          'CREATE_SALES',
          'VIEW_ALL_SALES',
          'MANAGE_CUSTOMERS',
          'VIEW_REPORTS',
          'VIEW_PROFIT',
        ]
      : ['VIEW_PRODUCTS', 'CREATE_SALES', 'MANAGE_CUSTOMERS']
  );
  const accessDocId = await computeAccessDocId(params.targetShop.ownerUid, emailLower);
  const deviceId = getWebDeviceId();
  const devLabel = (params.customDeviceName ?? '').trim().slice(0, 120) || getDefaultWebDeviceName();
  const platform = getWebPlatform();
  const cleanStaffName = (
    (params.staffName ?? '').trim() ||
    (fbUser.displayName ?? '').trim() ||
    emailLower.split('@')[0]
  ).slice(0, 120);

  const docRef = doc(firestoreDb, 'shop_access_directory', accessDocId);
  const existing = await getDoc(docRef).catch(() => null);
  const model: ShopAccessInviteCloud = {
    id: accessDocId,
    ownerUid: params.targetShop.ownerUid,
    ownerEmail: params.targetShop.ownerEmail,
    shopName: params.targetShop.shopName,
    staffEmail: emailLower,
    staffUid: fbUser.uid,
    staffName: cleanStaffName,
    role: roleEnum,
    permissions: perms,
    status: 'PENDING',
    requestedDeviceId: deviceId,
    requestedDeviceName: devLabel,
    requestedPlatform: platform,
  };

  if (existing && existing.exists()) {
    const curStatus = String(existing.data()?.status ?? '');
    if (curStatus === 'BLOCKED' || curStatus === 'REVOKED') {
      throw new Error(
        `Admin has ${curStatus} this Gmail from ${params.targetShop.shopName}`
      );
    }
    await updateDoc(docRef, {
      staffUid: fbUser.uid,
      staffName: cleanStaffName,
      requestedDeviceId: deviceId,
      requestedDeviceName: devLabel,
      requestedPlatform: platform,
      updatedAt: serverTimestamp(),
    });
  } else {
    await setDoc(docRef, {
      ownerUid: model.ownerUid,
      ownerEmail: model.ownerEmail,
      shopName: model.shopName,
      staffEmail: model.staffEmail,
      staffUid: model.staffUid,
      staffName: model.staffName,
      role: model.role,
      permissions: model.permissions,
      status: model.status,
      requestedDeviceId: model.requestedDeviceId,
      requestedDeviceName: model.requestedDeviceName,
      requestedPlatform: model.requestedPlatform,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }
  return model;
}

export async function cancelPendingJoinRequestWeb(accessDocId: string): Promise<void> {
  if (!accessDocId) return;
  await deleteDoc(doc(firestoreDb, 'shop_access_directory', accessDocId));
}

export async function inviteOrApproveStaffByEmailWeb(params: {
  ownerUid: string;
  ownerEmail: string;
  shopName: string;
  staffEmail: string;
  staffName: string;
  role: 'MANAGER' | 'SALES_STAFF';
  permissions: AppPermissionKey[];
  status?: string;
  pinHash?: string;
}): Promise<ShopAccessInviteCloud> {
  const cleanEmail = params.staffEmail.trim().toLowerCase();
  if (!cleanEmail || !cleanEmail.includes('@')) {
    throw new Error('Valid Gmail address is required');
  }
  const cleanOwnerEmail = params.ownerEmail.trim().toLowerCase();
  if (cleanOwnerEmail && cleanEmail === cleanOwnerEmail) {
    throw new Error('Admin email does not need a staff invite');
  }
  const mappedRole: CloudRole = params.role === 'MANAGER' ? 'MANAGER' : 'SALES_STAFF';
  const cleanStatus =
    params.status && ['ACTIVE', 'PENDING', 'BLOCKED', 'REVOKED'].includes(params.status)
      ? params.status
      : 'ACTIVE';
  const permsSerialized = serializePermissions(params.permissions);
  const accessDocId = await computeAccessDocId(params.ownerUid, cleanEmail);
  const cleanStaffName = (params.staffName.trim() || cleanEmail.split('@')[0]).slice(0, 120);
  const cleanPinHash = (params.pinHash ?? '').trim().slice(0, 256);

  await ensureOwnerShopProfileIndexWeb(params.ownerUid, params.ownerEmail, params.shopName).catch(
    () => undefined
  );

  const docRef = doc(firestoreDb, 'shop_access_directory', accessDocId);
  const existing = await getDoc(docRef).catch(() => null);
  const existingStaffUid = String(existing?.data()?.staffUid ?? '');
  const existingDeviceId = String(existing?.data()?.requestedDeviceId ?? '');
  const existingDeviceName = String(existing?.data()?.requestedDeviceName ?? '');
  const existingPlatform = String(existing?.data()?.requestedPlatform ?? '');
  const resolvedPinHash = cleanPinHash || String(existing?.data()?.pinHash ?? '');

  if (existing && existing.exists()) {
    await updateDoc(docRef, {
      ownerEmail: params.ownerEmail.trim(),
      shopName: params.shopName.trim() || 'MR Shop',
      staffName: cleanStaffName,
      role: mappedRole,
      permissions: permsSerialized,
      status: cleanStatus,
      ...(cleanPinHash ? { pinHash: cleanPinHash } : {}),
      updatedAt: serverTimestamp(),
    });
  } else {
    await setDoc(docRef, {
      ownerUid: params.ownerUid,
      ownerEmail: params.ownerEmail.trim(),
      shopName: params.shopName.trim() || 'MR Shop',
      staffEmail: cleanEmail,
      staffUid: '',
      staffName: cleanStaffName,
      role: mappedRole,
      permissions: permsSerialized,
      status: cleanStatus,
      requestedDeviceId: '',
      requestedDeviceName: '',
      requestedPlatform: '',
      ...(resolvedPinHash ? { pinHash: resolvedPinHash } : {}),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
  }

  if (existingStaffUid) {
    const aclStatus = cleanStatus === 'PENDING' ? 'REVOKED' : cleanStatus;
    const aclRef = doc(firestoreDb, 'users', params.ownerUid, 'staff_uids', existingStaffUid);
    const aclSnap = await getDoc(aclRef).catch(() => null);
    if (aclSnap && aclSnap.exists()) {
      await updateDoc(aclRef, {
        staffName: cleanStaffName,
        role: mappedRole,
        permissions: permsSerialized,
        status: aclStatus,
        ...(resolvedPinHash ? { pinHash: resolvedPinHash } : {}),
        updatedAt: serverTimestamp(),
      });
    } else if (aclStatus === 'ACTIVE') {
      await setDoc(aclRef, {
        ownerUid: params.ownerUid,
        staffUid: existingStaffUid,
        staffEmail: cleanEmail,
        staffName: cleanStaffName,
        accessDocId,
        role: mappedRole,
        permissions: permsSerialized,
        status: 'ACTIVE',
        ...(resolvedPinHash ? { pinHash: resolvedPinHash } : {}),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }

    if (existingDeviceId && cleanStatus === 'ACTIVE') {
      const devRef = doc(firestoreDb, 'users', params.ownerUid, 'devices', existingDeviceId);
      const devSnap = await getDoc(devRef).catch(() => null);
      if (devSnap && devSnap.exists()) {
        await updateDoc(devRef, {
          role: mappedRole,
          status: 'ACTIVE',
          updatedAt: serverTimestamp(),
        });
      } else {
        await setDoc(devRef, {
          ownerUid: params.ownerUid,
          deviceId: existingDeviceId,
          deviceName: existingDeviceName || existingDeviceId,
          platform: inferPlatformFromDeviceId(existingDeviceId, existingPlatform),
          userUid: existingStaffUid,
          userEmail: cleanEmail,
          userName: cleanStaffName,
          role: mappedRole,
          appVersion: '',
          status: 'ACTIVE',
          lastActiveAt: serverTimestamp(),
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      }
    }
  }

  return {
    id: accessDocId,
    ownerUid: params.ownerUid,
    ownerEmail: params.ownerEmail.trim(),
    shopName: params.shopName.trim(),
    staffEmail: cleanEmail,
    staffUid: existingStaffUid,
    staffName: cleanStaffName,
    role: mappedRole,
    permissions: permsSerialized,
    status: cleanStatus,
    requestedDeviceId: existingDeviceId,
    requestedDeviceName: existingDeviceName,
    requestedPlatform: existingPlatform,
    pinHash: resolvedPinHash,
  };
}

export async function updateStaffPinDirectWeb(params: {
  ownerUid: string;
  invite: ShopAccessInviteCloud;
  pinHash: string;
}): Promise<void> {
  const cleanHash = params.pinHash.trim().slice(0, 256);
  if (!cleanHash) throw new Error('PIN hash is required');
  const accessDocId =
    params.invite.id || (await computeAccessDocId(params.ownerUid, params.invite.staffEmail));
  await updateDoc(doc(firestoreDb, 'shop_access_directory', accessDocId), {
    pinHash: cleanHash,
    updatedAt: serverTimestamp(),
  });
  if (params.invite.staffUid) {
    await updateDoc(
      doc(firestoreDb, 'users', params.ownerUid, 'staff_uids', params.invite.staffUid),
      {
        pinHash: cleanHash,
        updatedAt: serverTimestamp(),
      }
    ).catch(() => undefined);
  }
}

export async function changeStaffGmailDirectWeb(params: {
  ownerUid: string;
  ownerEmail: string;
  shopName: string;
  oldInvite: ShopAccessInviteCloud;
  newStaffEmail: string;
  staffName: string;
  role: 'MANAGER' | 'SALES_STAFF';
  permissions: AppPermissionKey[];
  status?: string;
  pinHashOverride?: string;
}): Promise<ShopAccessInviteCloud> {
  const cleanNewEmail = params.newStaffEmail.trim().toLowerCase();
  if (!cleanNewEmail || !cleanNewEmail.includes('@')) {
    throw new Error('Valid Gmail address is required');
  }
  const effectivePinHash =
    (params.pinHashOverride ?? '').trim() || (params.oldInvite.pinHash ?? '').trim();

  if (cleanNewEmail === params.oldInvite.staffEmail.trim().toLowerCase()) {
    return inviteOrApproveStaffByEmailWeb({
      ownerUid: params.ownerUid,
      ownerEmail: params.ownerEmail,
      shopName: params.shopName,
      staffEmail: cleanNewEmail,
      staffName: params.staffName,
      role: params.role,
      permissions: params.permissions,
      status: params.status ?? 'ACTIVE',
      pinHash: effectivePinHash || undefined,
    });
  }

  const created = await inviteOrApproveStaffByEmailWeb({
    ownerUid: params.ownerUid,
    ownerEmail: params.ownerEmail,
    shopName: params.shopName,
    staffEmail: cleanNewEmail,
    staffName: params.staffName,
    role: params.role,
    permissions: params.permissions,
    status: params.status ?? 'ACTIVE',
    pinHash: effectivePinHash || undefined,
  });

  const oldDocId =
    params.oldInvite.id || (await computeAccessDocId(params.ownerUid, params.oldInvite.staffEmail));
  await deleteDoc(doc(firestoreDb, 'shop_access_directory', oldDocId)).catch(() => undefined);
  if (params.oldInvite.staffUid) {
    await deleteDoc(
      doc(firestoreDb, 'users', params.ownerUid, 'staff_uids', params.oldInvite.staffUid)
    ).catch(() => undefined);
  }
  return created;
}

export async function updateOwnStaffPinInCloudWeb(
  ownerUid: string,
  staffUid: string,
  pinHash: string
): Promise<void> {
  if (!ownerUid || !staffUid || ownerUid === staffUid || !pinHash.trim()) return;
  await updateDoc(doc(firestoreDb, 'users', ownerUid, 'staff_uids', staffUid), {
    pinHash: pinHash.trim(),
    updatedAt: serverTimestamp(),
  }).catch(() => undefined);
}

export async function publishNoticeWeb(notice: ShopNoticeCloud): Promise<void> {
  if (!notice.ownerUid || !notice.noticeUuid) {
    throw new Error('Missing owner UID or notice ID');
  }
  const resolvedRole: ShopNoticeCloud['targetRole'] =
    notice.targetRole === 'MANAGER' || notice.targetRole === 'SALES_STAFF'
      ? notice.targetRole
      : 'ALL';
  await setDoc(doc(firestoreDb, 'users', notice.ownerUid, 'notices', notice.noticeUuid), {
    ownerUid: notice.ownerUid,
    noticeUuid: notice.noticeUuid,
    title: notice.title.trim().slice(0, 160) || 'Notice',
    message: notice.message.trim().slice(0, 2000) || '-',
    targetRole: resolvedRole,
    senderName: notice.senderName.trim().slice(0, 128) || 'Admin',
    senderEmail: notice.senderEmail.trim().slice(0, 256),
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

export async function deleteNoticeWeb(ownerUid: string, noticeUuid: string): Promise<void> {
  if (!ownerUid || !noticeUuid) return;
  await deleteDoc(doc(firestoreDb, 'users', ownerUid, 'notices', noticeUuid));
}

export function subscribeNoticesWeb(
  ownerUid: string,
  cb: (notices: ShopNoticeCloud[]) => void
): Unsubscribe {
  if (!ownerUid) {
    cb([]);
    return () => undefined;
  }
  return onSnapshot(
    collection(firestoreDb, 'users', ownerUid, 'notices'),
    (snap) => {
      const list: ShopNoticeCloud[] = snap.docs
        .map((d) => {
          const data = d.data();
          const rawRole = String(data.targetRole ?? 'ALL').toUpperCase();
          const targetRole: ShopNoticeCloud['targetRole'] =
            rawRole === 'MANAGER' || rawRole === 'SALES_STAFF' ? rawRole : 'ALL';
          return {
            noticeUuid: String(data.noticeUuid ?? data.uuid ?? d.id),
            ownerUid: String(data.ownerUid ?? ownerUid),
            title: String(data.title ?? ''),
            message: String(data.message ?? ''),
            targetRole,
            senderName: String(data.senderName ?? 'Admin'),
            senderEmail: String(data.senderEmail ?? ''),
            createdAtMs: readTimestampMs(data.createdAt) || Number(data.createdAtMs ?? 0),
          };
        })
        .sort((a, b) => b.createdAtMs - a.createdAtMs);
      cb(list);
    },
    () => undefined
  );
}

export async function removeStaffAccessWeb(
  ownerUid: string,
  invite: ShopAccessInviteCloud
): Promise<void> {
  const accessDocId = invite.id || (await computeAccessDocId(ownerUid, invite.staffEmail));
  await deleteDoc(doc(firestoreDb, 'shop_access_directory', accessDocId));
  if (invite.staffUid) {
    await deleteDoc(doc(firestoreDb, 'users', ownerUid, 'staff_uids', invite.staffUid)).catch(
      () => undefined
    );
  }
}

export async function updateDeviceStatusWeb(
  ownerUid: string,
  deviceId: string,
  status: string
): Promise<void> {
  const cleanStatus = ['ACTIVE', 'PENDING', 'BLOCKED', 'REVOKED'].includes(status)
    ? status
    : 'BLOCKED';
  await updateDoc(doc(firestoreDb, 'users', ownerUid, 'devices', deviceId), {
    status: cleanStatus,
    updatedAt: serverTimestamp(),
  });
}

export async function renameDeviceWeb(
  ownerUid: string,
  deviceId: string,
  newName: string
): Promise<void> {
  const clean = newName.trim().slice(0, 120);
  if (!clean) throw new Error('Device name cannot be blank');
  await updateDoc(doc(firestoreDb, 'users', ownerUid, 'devices', deviceId), {
    deviceName: clean,
    updatedAt: serverTimestamp(),
  });
}

export async function removeDeviceWeb(ownerUid: string, deviceId: string): Promise<void> {
  await deleteDoc(doc(firestoreDb, 'users', ownerUid, 'devices', deviceId));
}

export function subscribeOwnerStaffInvites(
  ownerUid: string,
  cb: (invites: ShopAccessInviteCloud[]) => void
): Unsubscribe {
  if (!ownerUid) {
    cb([]);
    return () => undefined;
  }
  const q = query(
    collection(firestoreDb, 'shop_access_directory'),
    where('ownerUid', '==', ownerUid)
  );
  return onSnapshot(
    q,
    (snap) => {
      const rank = (st: string) => (st === 'PENDING' ? 0 : st === 'ACTIVE' ? 1 : 2);
      const list = snap.docs
        .map((d) => docToInvite(d.id, d.data()))
        .sort((a, b) => rank(a.status) - rank(b.status) || a.staffEmail.localeCompare(b.staffEmail));
      cb(list);
    },
    () => undefined
  );
}

export function subscribeOwnerDevices(
  ownerUid: string,
  cb: (devices: DeviceRegistrationCloud[]) => void
): Unsubscribe {
  if (!ownerUid) {
    cb([]);
    return () => undefined;
  }
  const col = collection(firestoreDb, 'users', ownerUid, 'devices');
  return onSnapshot(
    col,
    (snap) => {
      const list = snap.docs
        .map((d) => docToDevice(d.id, d.data()))
        .sort((a, b) => b.lastActiveAtMs - a.lastActiveAtMs);
      cb(list);
    },
    () => undefined
  );
}

export function subscribeInviteDoc(
  accessDocId: string,
  onInvite: (invite: ShopAccessInviteCloud | null) => void
): Unsubscribe {
  if (!accessDocId) return () => undefined;
  return onSnapshot(
    doc(firestoreDb, 'shop_access_directory', accessDocId),
    (snap) => {
      if (!snap.exists()) {
        onInvite(null);
      } else {
        onInvite(docToInvite(snap.id, snap.data()));
      }
    },
    () => undefined
  );
}

export function subscribeMyLiveAccessStateWeb(
  params: {
    ownerUid: string;
    uid: string;
    accessDocId: string;
  },
  cb: (snap: LiveMemberAccessSnapshot) => void
): Unsubscribe {
  if (!params.ownerUid || !params.uid) {
    return () => undefined;
  }
  const deviceId = getWebDeviceId();
  let aclUpdatedMs = 0;
  let invUpdatedMs = 0;
  let latest: LiveMemberAccessSnapshot = {
    deviceStatus: 'ACTIVE',
    deviceName: '',
    staffStatus: 'ACTIVE',
    role: '',
    permissions: '',
    pinHash: '',
    isRevokedOrRemoved: false,
  };

  const unsubDev = onSnapshot(
    doc(firestoreDb, 'users', params.ownerUid, 'devices', deviceId),
    (snap) => {
      if (snap.exists()) {
        const st = String(snap.data()?.status ?? '') || 'ACTIVE';
        latest = {
          ...latest,
          deviceStatus: st,
          deviceName: String(snap.data()?.deviceName ?? ''),
          isRevokedOrRemoved:
            st === 'BLOCKED' ||
            st === 'REVOKED' ||
            latest.staffStatus === 'BLOCKED' ||
            latest.staffStatus === 'REVOKED',
        };
        cb(latest);
      }
    },
    () => undefined
  );

  const isStaff = params.ownerUid !== params.uid;
  const unsubAcl = isStaff
    ? onSnapshot(
        doc(firestoreDb, 'users', params.ownerUid, 'staff_uids', params.uid),
        (snap) => {
          if (snap.exists()) {
            const st = String(snap.data()?.status ?? '') || 'ACTIVE';
            const aclPin = String(snap.data()?.pinHash ?? '').trim();
            aclUpdatedMs = readTimestampMs(snap.data()?.updatedAt);
            const nextPin =
              aclPin && (aclUpdatedMs >= invUpdatedMs || !latest.pinHash)
                ? aclPin
                : latest.pinHash;
            latest = {
              ...latest,
              staffStatus: st,
              role: String(snap.data()?.role ?? ''),
              permissions: String(snap.data()?.permissions ?? ''),
              pinHash: nextPin,
              isRevokedOrRemoved:
                st === 'BLOCKED' ||
                st === 'REVOKED' ||
                latest.deviceStatus === 'BLOCKED' ||
                latest.deviceStatus === 'REVOKED',
            };
            cb(latest);
          } else {
            latest = { ...latest, staffStatus: 'REVOKED', isRevokedOrRemoved: true };
            cb(latest);
          }
        },
        () => {
          latest = { ...latest, staffStatus: 'REVOKED', isRevokedOrRemoved: true };
          cb(latest);
        }
      )
    : undefined;

  const unsubInvite =
    isStaff && params.accessDocId
      ? onSnapshot(
          doc(firestoreDb, 'shop_access_directory', params.accessDocId),
          (snap) => {
            if (snap.exists()) {
              const st = String(snap.data()?.status ?? '');
              const invPin = String(snap.data()?.pinHash ?? '').trim();
              invUpdatedMs = readTimestampMs(snap.data()?.updatedAt);
              const blocked = st === 'BLOCKED' || st === 'REVOKED';
              const shouldAdoptInvitePin = Boolean(
                invPin && invPin !== latest.pinHash && (!latest.pinHash || invUpdatedMs >= aclUpdatedMs)
              );
              if (blocked || shouldAdoptInvitePin) {
                latest = {
                  ...latest,
                  staffStatus: blocked ? st : latest.staffStatus,
                  pinHash: shouldAdoptInvitePin ? invPin : latest.pinHash,
                  isRevokedOrRemoved: blocked || latest.isRevokedOrRemoved,
                };
                cb(latest);
              }
            } else {
              latest = { ...latest, staffStatus: 'REVOKED', isRevokedOrRemoved: true };
              cb(latest);
            }
          },
          () => undefined
        )
      : undefined;

  return () => {
    unsubDev();
    unsubAcl?.();
    unsubInvite?.();
  };
}
