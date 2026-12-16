import type { AccountRole, AppPermissionKey, ShopAccount } from '../types.ts';
import {
  hashPassword,
  hashPin,
  isValidPinFormat,
  verifyPassword,
  verifyPinFlexible,
} from './passwordHash.ts';
import {
  ALL_PERMISSIONS,
  cloudRoleToWebRole,
  defaultPermissionsForRole,
  deserializePermissions,
} from './rolePermissions.ts';

export type AuthAttemptResult =
  | { ok: true; account: ShopAccount }
  | { ok: false; error: 'INVALID' | 'DISABLED' };

export type AccountMutationResult =
  | { ok: true; accounts: ShopAccount[]; updated?: ShopAccount }
  | {
      ok: false;
      error:
        | 'INVALID_CURRENT_PASSWORD'
        | 'INVALID_CURRENT_PIN'
        | 'INVALID_PIN_FORMAT'
        | 'PASSWORD_TOO_SHORT'
        | 'USERNAME_REQUIRED'
        | 'USERNAME_TAKEN'
        | 'NOT_FOUND'
        | 'CANNOT_DELETE_SELF'
        | 'CANNOT_DISABLE_SELF';
    };

export async function authenticateByPassword(
  accounts: ShopAccount[],
  username: string,
  password: string
): Promise<AuthAttemptResult> {
  const cleanUser = username.trim().toLowerCase();
  if (!cleanUser || !password) return { ok: false, error: 'INVALID' };
  const target = accounts.find(
    (a) =>
      a.username.trim().toLowerCase() === cleanUser ||
      (a.email ?? '').trim().toLowerCase() === cleanUser
  );
  if (!target) return { ok: false, error: 'INVALID' };
  if (!target.isActive) return { ok: false, error: 'DISABLED' };
  const valid = await verifyPassword(password, target.passwordHash);
  return valid ? { ok: true, account: target } : { ok: false, error: 'INVALID' };
}

export async function authenticateByPin(
  accounts: ShopAccount[],
  username: string,
  pin: string
): Promise<AuthAttemptResult> {
  const cleanUser = username.trim().toLowerCase();
  const cleanPin = pin.trim();
  if (cleanPin.length < 4 || cleanPin.length > 8 || !/^\d+$/.test(cleanPin)) {
    return { ok: false, error: 'INVALID' };
  }

  if (cleanUser) {
    const target = accounts.find(
      (a) =>
        a.username.trim().toLowerCase() === cleanUser ||
        (a.email ?? '').trim().toLowerCase() === cleanUser
    );
    if (!target) return { ok: false, error: 'INVALID' };
    if (!target.isActive) return { ok: false, error: 'DISABLED' };
    if (!target.pinHash) return { ok: false, error: 'INVALID' };
    const valid = await verifyPinFlexible(cleanPin, target.pinHash);
    return valid ? { ok: true, account: target } : { ok: false, error: 'INVALID' };
  }

  const candidates = accounts.filter((a) => a.isActive && a.pinHash.trim().length > 0);
  for (const candidate of candidates) {
    if (await verifyPinFlexible(cleanPin, candidate.pinHash)) {
      return { ok: true, account: candidate };
    }
  }
  return { ok: false, error: 'INVALID' };
}

export async function updateAccountPin(
  accounts: ShopAccount[],
  accountUuid: string,
  currentPin: string,
  newPin: string,
  skipCurrentVerify = false
): Promise<AccountMutationResult> {
  const target = accounts.find((a) => a.uuid === accountUuid);
  if (!target) return { ok: false, error: 'NOT_FOUND' };

  const cleanNewPin = String(newPin ?? '').trim();
  if (!isValidPinFormat(cleanNewPin)) {
    return { ok: false, error: 'INVALID_PIN_FORMAT' };
  }

  if (!skipCurrentVerify && target.pinHash.trim().length > 0) {
    const currentOk = await verifyPinFlexible(currentPin, target.pinHash);
    if (!currentOk) {
      return { ok: false, error: 'INVALID_CURRENT_PIN' };
    }
  }

  const nextPinHash = await hashPin(cleanNewPin);
  const updated: ShopAccount = {
    ...target,
    pinHash: nextPinHash,
    mustChangePassword: false,
    updatedAt: Date.now(),
  };

  return {
    ok: true,
    updated,
    accounts: accounts.map((a) => (a.uuid === target.uuid ? updated : a)),
  };
}

export async function updateAccountPassword(
  accounts: ShopAccount[],
  accountUuid: string,
  currentPassword: string,
  newPassword: string,
  optionalNewPin?: string
): Promise<AccountMutationResult> {
  const target = accounts.find((a) => a.uuid === accountUuid);
  if (!target) return { ok: false, error: 'NOT_FOUND' };
  const currentOk = await verifyPassword(currentPassword, target.passwordHash);
  if (!currentOk) return { ok: false, error: 'INVALID_CURRENT_PASSWORD' };
  if (newPassword.length < 6) return { ok: false, error: 'PASSWORD_TOO_SHORT' };

  const cleanPin = (optionalNewPin ?? '').trim();
  if (cleanPin.length > 0 && !isValidPinFormat(cleanPin)) {
    return { ok: false, error: 'INVALID_PIN_FORMAT' };
  }
  const nextHash = await hashPassword(newPassword);
  const nextPinHash = cleanPin.length > 0 ? await hashPin(cleanPin) : target.pinHash;

  const updated: ShopAccount = {
    ...target,
    passwordHash: nextHash,
    pinHash: nextPinHash,
    mustChangePassword: false,
    updatedAt: Date.now(),
  };

  return {
    ok: true,
    updated,
    accounts: accounts.map((a) => (a.uuid === target.uuid ? updated : a)),
  };
}

export async function upsertStaffAccountList(
  accounts: ShopAccount[],
  actorUuid: string,
  input: {
    uuid?: string;
    username: string;
    fullName: string;
    role: AccountRole;
    permissions?: AppPermissionKey[];
    password?: string;
    pin?: string;
    isActive: boolean;
  },
  idGenerator: () => string
): Promise<AccountMutationResult> {
  const cleanUser = input.username.trim();
  const cleanName = input.fullName.trim();
  if (!cleanUser || !cleanName) return { ok: false, error: 'USERNAME_REQUIRED' };

  const duplicate = accounts.find(
    (a) =>
      a.username.trim().toLowerCase() === cleanUser.toLowerCase() &&
      a.uuid !== input.uuid
  );
  if (duplicate) return { ok: false, error: 'USERNAME_TAKEN' };

  const existing = input.uuid ? accounts.find((a) => a.uuid === input.uuid) : undefined;
  if (existing && existing.uuid === actorUuid && !input.isActive) {
    return { ok: false, error: 'CANNOT_DISABLE_SELF' };
  }

  const rawPw = input.password ?? '';
  if (!existing && rawPw.length < 6) return { ok: false, error: 'PASSWORD_TOO_SHORT' };
  if (existing && rawPw.length > 0 && rawPw.length < 6) {
    return { ok: false, error: 'PASSWORD_TOO_SHORT' };
  }

  const cleanPin = (input.pin ?? '').trim();
  if (cleanPin.length > 0 && !isValidPinFormat(cleanPin)) {
    return { ok: false, error: 'INVALID_PIN_FORMAT' };
  }
  const now = Date.now();
  const passwordHash =
    rawPw.length >= 6 ? await hashPassword(rawPw) : existing?.passwordHash ?? '';
  const pinHash =
    cleanPin.length > 0
      ? await hashPin(cleanPin)
      : existing?.pinHash ?? '';
  const permissions = deserializePermissions(
    input.permissions ?? existing?.permissions,
    input.role
  );

  const saved: ShopAccount = {
    uuid: existing?.uuid ?? idGenerator(),
    username: cleanUser,
    email: existing?.email || (cleanUser.includes('@') ? cleanUser.toLowerCase() : undefined),
    fullName: cleanName,
    role: input.role,
    permissions,
    passwordHash,
    pinHash,
    biometricCredentialId: existing?.biometricCredentialId,
    mustChangePassword:
      existing && rawPw.length >= 6
        ? false
        : existing?.mustChangePassword ?? false,
    isActive: input.isActive,
    createdAt: existing?.createdAt ?? now,
    updatedAt: now,
  };

  return {
    ok: true,
    updated: saved,
    accounts: existing
      ? accounts.map((a) => (a.uuid === saved.uuid ? saved : a))
      : [...accounts, saved],
  };
}

export function removeStaffAccountFromList(
  accounts: ShopAccount[],
  actorUuid: string,
  targetUuid: string
): AccountMutationResult {
  if (actorUuid === targetUuid) return { ok: false, error: 'CANNOT_DELETE_SELF' };
  const target = accounts.find((a) => a.uuid === targetUuid);
  if (!target) return { ok: false, error: 'NOT_FOUND' };
  return {
    ok: true,
    accounts: accounts.filter((a) => a.uuid !== targetUuid),
  };
}

export type GoogleLoginResolution =
  | { ok: true; account: ShopAccount; accounts: ShopAccount[] }
  | { ok: false; error: 'DISABLED' | 'NO_ACCOUNT' };

export function resolveGoogleLoginAccount(
  accounts: ShopAccount[],
  googleUser: { uid: string; email?: string | null; displayName?: string | null }
): GoogleLoginResolution {
  const normalizedEmail = (googleUser.email ?? '').trim().toLowerCase();
  const emailMatch = normalizedEmail
    ? accounts.find(
        (a) =>
          (a.username ?? '').trim().toLowerCase() === normalizedEmail ||
          (a.email ?? '').trim().toLowerCase() === normalizedEmail
      )
    : undefined;

  if (emailMatch && !emailMatch.isActive) {
    return { ok: false, error: 'DISABLED' };
  }

  const target =
    emailMatch ??
    accounts.find((a) => a.isActive && (a.username ?? '').trim().toLowerCase() === 'admin') ??
    accounts.find((a) => a.isActive && a.role === 'ADMINISTRATOR') ??
    accounts.find((a) => a.isActive);

  if (!target) {
    return { ok: false, error: 'NO_ACCOUNT' };
  }

  const cleanDisplayName = (googleUser.displayName ?? '').trim();
  const shouldUpdateProfile =
    target.mustChangePassword ||
    (cleanDisplayName.length > 0 && target.fullName === 'Shop Administrator') ||
    (normalizedEmail.length > 0 && target.email !== normalizedEmail);

  if (!shouldUpdateProfile) {
    return { ok: true, account: target, accounts };
  }

  const updated: ShopAccount = {
    ...target,
    email: normalizedEmail || target.email,
    fullName:
      cleanDisplayName.length > 0 && target.fullName === 'Shop Administrator'
        ? cleanDisplayName
        : target.fullName,
    mustChangePassword: false,
    updatedAt: Date.now(),
  };

  return {
    ok: true,
    account: updated,
    accounts: accounts.map((a) => (a.uuid === updated.uuid ? updated : a)),
  };
}

export async function resolveCloudMemberAccount(
  accounts: ShopAccount[],
  info: {
    uid: string;
    email?: string | null;
    displayName?: string | null;
    cloudRole: string;
    permissionsRaw?: string;
    isOwner: boolean;
    remotePinHash?: string;
  }
): Promise<{ account: ShopAccount; accounts: ShopAccount[] }> {
  const cleanEmail = (info.email ?? '').trim().toLowerCase();
  const cleanDisplayName = (info.displayName ?? '').trim();
  const cleanRemotePin = (info.remotePinHash ?? '').trim();
  const now = Date.now();

  if (info.isOwner) {
    const emailMatch = cleanEmail
      ? accounts.find(
          (a) =>
            (a.email ?? '').trim().toLowerCase() === cleanEmail ||
            (a.username ?? '').trim().toLowerCase() === cleanEmail
        )
      : undefined;
    const base =
      emailMatch ??
      accounts.find((a) => (a.username ?? '').trim().toLowerCase() === 'admin') ??
      accounts.find((a) => a.isActive && a.role === 'ADMINISTRATOR') ??
      accounts.find((a) => a.isActive);

    const updated: ShopAccount = base
      ? {
          ...base,
          email: cleanEmail || base.email,
          fullName:
            cleanDisplayName &&
            (base.fullName === 'Shop Administrator' || !base.fullName.trim())
              ? cleanDisplayName
              : base.fullName,
          role: 'ADMINISTRATOR',
          permissions: [...ALL_PERMISSIONS],
          pinHash: cleanRemotePin || base.pinHash,
          mustChangePassword: false,
          isActive: true,
          updatedAt: now,
        }
      : {
          uuid: `cloud-${info.uid}`,
          username: cleanEmail || 'admin',
          email: cleanEmail || undefined,
          fullName: cleanDisplayName || 'Shop Administrator',
          role: 'ADMINISTRATOR',
          permissions: [...ALL_PERMISSIONS],
          passwordHash: '',
          pinHash: cleanRemotePin,
          mustChangePassword: false,
          isActive: true,
          createdAt: now,
          updatedAt: now,
        };

    const exists = accounts.some((a) => a.uuid === updated.uuid);
    return {
      account: updated,
      accounts: exists
        ? accounts.map((a) => (a.uuid === updated.uuid ? updated : a))
        : [...accounts, updated],
    };
  }

  const webRole = cloudRoleToWebRole(info.cloudRole);
  const perms = deserializePermissions(
    info.permissionsRaw && info.permissionsRaw.trim().length > 0
      ? info.permissionsRaw
      : defaultPermissionsForRole(webRole),
    webRole
  );
  const cloudUuid = `cloud-${info.uid}`;
  const existing = accounts.find(
    (a) =>
      a.uuid === cloudUuid ||
      (cleanEmail.length > 0 &&
        ((a.email ?? '').trim().toLowerCase() === cleanEmail ||
          (a.username ?? '').trim().toLowerCase() === cleanEmail))
  );

  const memberAccount: ShopAccount = {
    uuid: existing?.uuid || cloudUuid,
    username: cleanEmail || existing?.username || info.uid,
    email: cleanEmail || existing?.email,
    fullName:
      cleanDisplayName ||
      existing?.fullName ||
      (cleanEmail ? cleanEmail.split('@')[0] : 'Staff Member'),
    role: webRole,
    permissions: perms,
    passwordHash: existing?.passwordHash ?? '',
    pinHash: cleanRemotePin || existing?.pinHash || '',
    biometricCredentialId: existing?.biometricCredentialId,
    mustChangePassword: false,
    isActive: true,
    createdAt: existing?.createdAt ?? now,
    updatedAt: now,
  };

  const exists = accounts.some((a) => a.uuid === memberAccount.uuid);
  return {
    account: memberAccount,
    accounts: exists
      ? accounts.map((a) => (a.uuid === memberAccount.uuid ? memberAccount : a))
      : [...accounts, memberAccount],
  };
}

export function resolvePinResetTargetAccount(
  accounts: ShopAccount[],
  currentAccountUuid: string | null | undefined,
  verifiedEmail?: string,
  ownerEmailHint?: string
): ShopAccount | undefined {
  const emailLower = (verifiedEmail ?? '').trim().toLowerCase();
  const ownerHint = (ownerEmailHint ?? '').trim().toLowerCase();

  if (currentAccountUuid) {
    const current = accounts.find((a) => a.uuid === currentAccountUuid && a.isActive);
    if (!current) return undefined;
    if (!emailLower) return current;
    const currEmail = (current.email ?? '').trim().toLowerCase();
    const currUser = (current.username ?? '').trim().toLowerCase();
    if (currEmail === emailLower || currUser === emailLower) return current;
    if (
      !currEmail &&
      current.role === 'ADMINISTRATOR' &&
      (!ownerHint || ownerHint === emailLower)
    ) {
      return current;
    }
    return undefined;
  }

  if (!emailLower) return undefined;

  const directMatch = accounts.find(
    (a) =>
      a.isActive &&
      ((a.email ?? '').trim().toLowerCase() === emailLower ||
        (a.username ?? '').trim().toLowerCase() === emailLower)
  );
  if (directMatch) return directMatch;

  if (ownerHint && ownerHint === emailLower) {
    return accounts.find((a) => a.isActive && a.role === 'ADMINISTRATOR');
  }

  const hasAnyEmailBoundAccount = accounts.some(
    (a) => a.isActive && ((a.email ?? '').includes('@') || (a.username ?? '').includes('@'))
  );
  if (!ownerHint && !hasAnyEmailBoundAccount) {
    return accounts.find((a) => a.isActive && a.role === 'ADMINISTRATOR');
  }

  return undefined;
}
