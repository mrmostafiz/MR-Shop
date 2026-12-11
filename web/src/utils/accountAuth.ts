import type { AccountRole, ShopAccount } from '../types';
import { hashPassword, sha256HexSafe, verifyPassword } from './passwordHash.ts';

export type AuthAttemptResult =
  | { ok: true; account: ShopAccount }
  | { ok: false; error: 'INVALID' | 'DISABLED' };

export type AccountMutationResult =
  | { ok: true; accounts: ShopAccount[]; updated?: ShopAccount }
  | {
      ok: false;
      error:
        | 'INVALID_CURRENT_PASSWORD'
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
  const target = accounts.find((a) => a.username.trim().toLowerCase() === cleanUser);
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
  if (!cleanUser || cleanPin.length < 4) return { ok: false, error: 'INVALID' };
  const target = accounts.find((a) => a.username.trim().toLowerCase() === cleanUser);
  if (!target) return { ok: false, error: 'INVALID' };
  if (!target.isActive) return { ok: false, error: 'DISABLED' };
  if (!target.pinHash) return { ok: false, error: 'INVALID' };
  const candidate = await sha256HexSafe(`mrshop_pin_v1:${cleanPin}`);
  return candidate === target.pinHash
    ? { ok: true, account: target }
    : { ok: false, error: 'INVALID' };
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

  const nextHash = await hashPassword(newPassword);
  const cleanPin = (optionalNewPin ?? '').trim();
  const nextPinHash =
    cleanPin.length >= 4 && cleanPin.length <= 8
      ? await sha256HexSafe(`mrshop_pin_v1:${cleanPin}`)
      : optionalNewPin === ''
        ? target.pinHash
        : target.pinHash;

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

  const now = Date.now();
  const passwordHash =
    rawPw.length >= 6 ? await hashPassword(rawPw) : existing?.passwordHash ?? '';
  const cleanPin = (input.pin ?? '').trim();
  const pinHash =
    cleanPin.length >= 4 && cleanPin.length <= 8
      ? await sha256HexSafe(`mrshop_pin_v1:${cleanPin}`)
      : existing?.pinHash ?? '';

  const saved: ShopAccount = {
    uuid: existing?.uuid ?? idGenerator(),
    username: cleanUser,
    fullName: cleanName,
    role: input.role,
    passwordHash,
    pinHash,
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
    ? accounts.find((a) => (a.username ?? '').trim().toLowerCase() === normalizedEmail)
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
    (cleanDisplayName.length > 0 && target.fullName === 'Shop Administrator');

  if (!shouldUpdateProfile) {
    return { ok: true, account: target, accounts };
  }

  const updated: ShopAccount = {
    ...target,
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
