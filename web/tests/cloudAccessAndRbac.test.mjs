import test from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import { computeAccessDocId, shopCodeForOwner } from '../src/sync/cloudAccessHelpers.ts';
import { decideAutoSync } from '../src/sync/cloudMerge.ts';
import {
  ALL_PERMISSIONS,
  cloudRoleToWebRole,
  defaultPermissionsForRole,
  deserializePermissions,
  hasPermission,
  serializePermissions,
  webRoleToCloudRole,
} from '../src/utils/rolePermissions.ts';
import { resolveCloudMemberAccount } from '../src/utils/accountAuth.ts';
import { clearBusinessWorkspaceForShopSwitch, createDefaultState } from '../src/db/storage.ts';
import { createDefaultAdminAccount } from '../src/utils/passwordHash.ts';

test('v1.9.5 shopCodeForOwner and computeAccessDocId normalize identically to Android', async () => {
  assert.equal(shopCodeForOwner('alice-123_xyz'), 'ALICE123');
  assert.equal(shopCodeForOwner('uid'), 'UIDXXXXX');

  const email = 'Rahim.Manager@GMAIL.com ';
  const idA = await computeAccessDocId('ownerUid1', email);
  const idB = await computeAccessDocId('ownerUid1', 'rahim.manager@gmail.com');
  assert.equal(idA, idB);

  const expectedHash = crypto
    .createHash('sha256')
    .update('rahim.manager@gmail.com', 'utf8')
    .digest('hex')
    .slice(0, 24);
  assert.equal(idA, `ownerUid1__${expectedHash}`);
});

test('v1.9.5 decideAutoSync blocks cloud sync completely when device/access is BLOCKED, REVOKED, or PENDING', () => {
  const active = {
    loaded: true,
    isOnline: true,
    hasFirebaseUser: true,
    hasSheetsUrl: false,
    pendingCount: 3,
    forceManualSync: true,
    lastCloudSyncAt: 0,
    cloudDeviceStatus: 'ACTIVE',
  };
  assert.equal(decideAutoSync(active).shouldRun, true);

  for (const status of ['BLOCKED', 'REVOKED', 'PENDING']) {
    assert.deepEqual(decideAutoSync({ ...active, cloudDeviceStatus: status }), {
      shouldPush: false,
      shouldPull: false,
      shouldRun: false,
    });
  }
});

test('v1.9.5 rolePermissions enforces Administrator, Manager, and Salesman permissions strictly', () => {
  assert.equal(cloudRoleToWebRole('SALES_STAFF'), 'CASHIER');
  assert.equal(cloudRoleToWebRole('MANAGER'), 'MANAGER');
  assert.equal(cloudRoleToWebRole('ADMINISTRATOR'), 'ADMINISTRATOR');
  assert.equal(webRoleToCloudRole('CASHIER'), 'SALES_STAFF');
  assert.equal(webRoleToCloudRole('MANAGER'), 'MANAGER');

  const salesDefaults = defaultPermissionsForRole('CASHIER');
  assert.equal(salesDefaults.includes('CREATE_SALES'), true);
  assert.equal(salesDefaults.includes('VIEW_PRODUCTS'), true);
  assert.equal(salesDefaults.includes('VIEW_PROFIT'), false);
  assert.equal(salesDefaults.includes('MANAGE_USERS'), false);

  const serialized = serializePermissions(['VIEW_PRODUCTS', 'CREATE_SALES', 'VIEW_REPORTS']);
  const parsed = deserializePermissions(serialized, 'CASHIER');
  assert.deepEqual(parsed, ['VIEW_PRODUCTS', 'CREATE_SALES', 'VIEW_REPORTS']);

  // Fallback when empty or corrupt
  assert.deepEqual(deserializePermissions('', 'MANAGER'), defaultPermissionsForRole('MANAGER'));

  const now = Date.now();
  const salesmanAcct = {
    uuid: 'cloud-s1',
    username: 'karim@gmail.com',
    fullName: 'Karim',
    role: 'CASHIER',
    permissions: parsed,
    passwordHash: '',
    pinHash: '',
    mustChangePassword: false,
    isActive: true,
    createdAt: now,
    updatedAt: now,
  };
  assert.equal(hasPermission(salesmanAcct, 'CREATE_SALES'), true);
  assert.equal(hasPermission(salesmanAcct, 'VIEW_REPORTS'), true);
  assert.equal(hasPermission(salesmanAcct, 'VIEW_PROFIT'), false);
  assert.equal(hasPermission(salesmanAcct, 'MANAGE_USERS'), false);
  assert.equal(hasPermission({ ...salesmanAcct, isActive: false }, 'CREATE_SALES'), false);

  const adminAcct = {
    ...salesmanAcct,
    role: 'ADMINISTRATOR',
    permissions: [],
  };
  for (const perm of ALL_PERMISSIONS) {
    assert.equal(hasPermission(adminAcct, perm), true);
  }
});

test('v1.9.5 resolveCloudMemberAccount handles Owner and Personal-Gmail Staff roles with live permission updates', async () => {
  const defaultAdmin = await createDefaultAdminAccount();

  // Owner Gmail resolves to ADMINISTRATOR with all permissions
  const ownerRes = await resolveCloudMemberAccount([defaultAdmin], {
    uid: 'owner-uid',
    email: 'owner@gmail.com',
    displayName: 'Shop Owner',
    cloudRole: 'ADMINISTRATOR',
    isOwner: true,
  });
  assert.equal(ownerRes.account.role, 'ADMINISTRATOR');
  assert.equal(ownerRes.account.fullName, 'Shop Owner');
  assert.equal(ownerRes.account.permissions?.length, ALL_PERMISSIONS.length);

  // Manager Gmail creates cloud-backed local operator account with custom permissions
  const mgrRes = await resolveCloudMemberAccount(ownerRes.accounts, {
    uid: 'mgr-uid',
    email: 'Rahim.Manager@gmail.com',
    displayName: 'Rahim Mia',
    cloudRole: 'MANAGER',
    permissionsRaw: 'VIEW_PRODUCTS,CREATE_SALES,VIEW_REPORTS,VIEW_PROFIT',
    isOwner: false,
  });
  assert.equal(mgrRes.account.uuid, 'cloud-mgr-uid');
  assert.equal(mgrRes.account.username, 'rahim.manager@gmail.com');
  assert.equal(mgrRes.account.role, 'MANAGER');
  assert.equal(hasPermission(mgrRes.account, 'VIEW_PROFIT'), true);
  assert.equal(hasPermission(mgrRes.account, 'MANAGE_USERS'), false);

  // Live role/permission update from Admin reuses same account and updates permissions
  const updatedRes = await resolveCloudMemberAccount(mgrRes.accounts, {
    uid: 'mgr-uid',
    email: 'rahim.manager@gmail.com',
    displayName: 'Rahim Mia',
    cloudRole: 'SALES_STAFF',
    permissionsRaw: 'VIEW_PRODUCTS,CREATE_SALES',
    isOwner: false,
  });
  assert.equal(updatedRes.account.role, 'CASHIER');
  assert.equal(hasPermission(updatedRes.account, 'VIEW_PROFIT'), false);
  assert.equal(hasPermission(updatedRes.account, 'CREATE_SALES'), true);
});

test('v1.9.5 clearBusinessWorkspaceForShopSwitch isolates shop workspace when switching connected shops', () => {
  const state = createDefaultState();
  state.products = [
    {
      uuid: 'p-old',
      name: 'Old Shop TV',
      sku: 'TV-1',
      barcode: '111',
      category: 'TV',
      brand: 'LG',
      modelNumber: 'X1',
      purchasePrice: 10000,
      sellingPrice: 12000,
      wholesalePrice: 11500,
      currentStock: 5,
      minStockAlert: 2,
      supplierName: '',
      warrantyPeriod: '',
      serialOrImei: '',
      status: 'ACTIVE',
      createdAt: 1000,
      updatedAt: 1000,
      syncStatus: 'SYNCED',
    },
  ];
  state.syncQueue = [
    {
      uuid: 'q-1',
      entityType: 'PRODUCTS',
      entityUuid: 'p-old',
      operation: 'UPSERT',
      payloadSummary: '{}',
      status: 'PENDING',
      createdAt: 1000,
    },
  ];
  state.settings.lastCloudSyncAt = 999999;
  state.settings.settingsUpdatedAt = 888888;

  const cleared = clearBusinessWorkspaceForShopSwitch(state);
  assert.equal(cleared.products.length, 0);
  assert.equal(cleared.suppliers.length, 0);
  assert.equal(cleared.sales.length, 0);
  assert.equal(cleared.syncQueue.length, 0);
  assert.equal(cleared.customers.length, 1);
  assert.equal(cleared.customers[0].isDefault, true);
  assert.equal(cleared.settings.lastCloudSyncAt, 0);
  assert.equal(cleared.settings.settingsUpdatedAt, 0);
});
