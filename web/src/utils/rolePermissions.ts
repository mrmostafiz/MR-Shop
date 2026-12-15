import type { AccountRole, AppPermissionKey, CloudRole, LanguageCode, ShopAccount } from '../types.ts';

export const ALL_PERMISSIONS: readonly AppPermissionKey[] = [
  'MANAGE_USERS',
  'MANAGE_PRODUCTS',
  'VIEW_PRODUCTS',
  'MANAGE_STOCK',
  'CREATE_SALES',
  'VIEW_ALL_SALES',
  'MANAGE_EXPENSES',
  'MANAGE_PAYMENTS',
  'MANAGE_CUSTOMERS',
  'VIEW_REPORTS',
  'VIEW_PROFIT',
  'CONFIGURE_SHEETS',
  'BACKUP_RESTORE',
  'CHANGE_SETTINGS',
];

export const EDITABLE_STAFF_PERMISSIONS: readonly AppPermissionKey[] = [
  'CREATE_SALES',
  'VIEW_ALL_SALES',
  'VIEW_PRODUCTS',
  'MANAGE_PRODUCTS',
  'MANAGE_STOCK',
  'MANAGE_CUSTOMERS',
  'MANAGE_PAYMENTS',
  'MANAGE_EXPENSES',
  'VIEW_REPORTS',
  'VIEW_PROFIT',
  'CHANGE_SETTINGS',
];

const PERM_SET = new Set<AppPermissionKey>(ALL_PERMISSIONS);

export function cloudRoleToWebRole(rawRole: string | undefined | null): AccountRole {
  const upper = String(rawRole ?? '').trim().toUpperCase();
  if (upper === 'ADMINISTRATOR') return 'ADMINISTRATOR';
  if (upper === 'MANAGER' || upper === 'ACCOUNTANT') return 'MANAGER';
  return 'CASHIER';
}

export function webRoleToCloudRole(role: AccountRole | string | undefined | null): CloudRole {
  const upper = String(role ?? '').trim().toUpperCase();
  if (upper === 'ADMINISTRATOR') return 'ADMINISTRATOR';
  if (upper === 'MANAGER') return 'MANAGER';
  return 'SALES_STAFF';
}

export function defaultPermissionsForRole(role: AccountRole | string): AppPermissionKey[] {
  const webRole = cloudRoleToWebRole(role);
  if (webRole === 'ADMINISTRATOR') {
    return [...ALL_PERMISSIONS];
  }
  if (webRole === 'MANAGER') {
    return [
      'MANAGE_PRODUCTS',
      'VIEW_PRODUCTS',
      'MANAGE_STOCK',
      'CREATE_SALES',
      'VIEW_ALL_SALES',
      'MANAGE_CUSTOMERS',
      'VIEW_REPORTS',
      'VIEW_PROFIT',
    ];
  }
  return ['VIEW_PRODUCTS', 'CREATE_SALES', 'MANAGE_CUSTOMERS'];
}

export function serializePermissions(perms: Iterable<AppPermissionKey>): string {
  const seen = new Set<AppPermissionKey>();
  for (const p of perms) {
    if (PERM_SET.has(p)) seen.add(p);
  }
  return Array.from(seen).join(',');
}

export function deserializePermissions(
  raw: string | AppPermissionKey[] | undefined | null,
  fallbackRole: AccountRole | string
): AppPermissionKey[] {
  if (Array.isArray(raw)) {
    const valid = raw.filter((p): p is AppPermissionKey => PERM_SET.has(p));
    return valid.length > 0 ? Array.from(new Set(valid)) : defaultPermissionsForRole(fallbackRole);
  }
  const clean = String(raw ?? '').trim();
  if (!clean) return defaultPermissionsForRole(fallbackRole);
  const parsed = clean
    .split(',')
    .map((tok) => tok.trim().toUpperCase() as AppPermissionKey)
    .filter((tok) => PERM_SET.has(tok));
  return parsed.length > 0 ? Array.from(new Set(parsed)) : defaultPermissionsForRole(fallbackRole);
}

export function getEffectivePermissions(account: ShopAccount | null | undefined): Set<AppPermissionKey> {
  if (!account) return new Set();
  if (account.role === 'ADMINISTRATOR') return new Set(ALL_PERMISSIONS);
  return new Set(deserializePermissions(account.permissions, account.role));
}

export function hasPermission(
  account: ShopAccount | null | undefined,
  permission: AppPermissionKey
): boolean {
  if (!account) return false;
  if (!account.isActive) return false;
  if (account.role === 'ADMINISTRATOR') return true;
  return getEffectivePermissions(account).has(permission);
}

export function permissionTitle(perm: AppPermissionKey, lang: LanguageCode): string {
  const bn = lang === 'bn';
  switch (perm) {
    case 'MANAGE_USERS':
      return bn ? 'ইউজার ও পারমিশন নিয়ন্ত্রণ' : 'Manage Users & Roles';
    case 'MANAGE_PRODUCTS':
      return bn ? 'পণ্য যোগ, সম্পাদনা ও মুছুন' : 'Add / Edit / Delete Products';
    case 'VIEW_PRODUCTS':
      return bn ? 'পণ্য তালিকা দেখুন' : 'View Products';
    case 'MANAGE_STOCK':
      return bn ? 'স্টক ও ক্রয় নিয়ন্ত্রণ' : 'Manage Stock & Purchases';
    case 'CREATE_SALES':
      return bn ? 'বিক্রয় ও ইনভয়েস তৈরি' : 'Create Sales & Invoices';
    case 'VIEW_ALL_SALES':
      return bn ? 'সকল বিক্রয় দেখুন' : 'View All Sales';
    case 'MANAGE_EXPENSES':
      return bn ? 'খরচ ব্যবস্থাপনা' : 'Manage Expenses';
    case 'MANAGE_PAYMENTS':
      return bn ? 'পেমেন্ট ও বাকি নিয়ন্ত্রণ' : 'Manage Payments & Due';
    case 'MANAGE_CUSTOMERS':
      return bn ? 'ক্রেতা ও সাপ্লায়ার নিয়ন্ত্রণ' : 'Manage Customers & Suppliers';
    case 'VIEW_REPORTS':
      return bn ? 'ব্যবসায়িক রিপোর্ট দেখুন' : 'View Business Reports';
    case 'VIEW_PROFIT':
      return bn ? 'ক্রয়মূল্য ও লাভ দেখুন' : 'View Profit & Cost Prices';
    case 'CONFIGURE_SHEETS':
      return bn ? 'Google Sheets সংযোগ' : 'Configure Google Sheets';
    case 'BACKUP_RESTORE':
      return bn ? 'ব্যাকআপ ও রিস্টোর' : 'Backup & Restore Data';
    case 'CHANGE_SETTINGS':
      return bn ? 'দোকানের সেটিংস পরিবর্তন' : 'Change Shop Settings';
  }
}
