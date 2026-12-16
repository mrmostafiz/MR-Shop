import test from 'node:test';
import assert from 'node:assert/strict';
import {
  buildBusinessContext,
  computeTallyEntriesWithBalance,
} from '../src/utils/businessAnalytics.ts';
import { parsePlainBackupJson } from '../src/utils/backup.ts';
import {
  AiSetupRequiredError,
  isAppCheckOrAuthError,
  isModelFallbackEligibleError,
  parseGeminiSseLine,
} from '../src/ai/aiHelpers.ts';
import {
  extractScanCandidates,
  findProductByScan,
  findProductByScanCandidates,
  normalizeBarcodeInput,
} from '../src/utils/barcodeMatch.ts';
import {
  localizeInvoiceCustomerName,
  localizePaymentMethod,
} from '../src/i18n/strings.ts';
import { decideAutoSync, mergeCloudDocsIntoState } from '../src/sync/cloudMerge.ts';
import {
  createDefaultAdminAccount,
  hashPassword,
  sha256HexSafe,
  verifyPassword,
  verifyPinFlexible,
} from '../src/utils/passwordHash.ts';
import {
  authenticateByPassword,
  authenticateByPin,
  removeStaffAccountFromList,
  resolveGoogleLoginAccount,
  resolvePinResetTargetAccount,
  updateAccountPassword,
  upsertStaffAccountList,
} from '../src/utils/accountAuth.ts';
import { formatSheetsHttpError, pingAppsScript } from '../src/sync/appsScript.ts';

function sampleState(nowMs) {
  return {
    products: [
      {
        uuid: 'p1',
        name: 'Anker 65W GaN',
        sku: 'ANK-65',
        barcode: '123456',
        category: 'Charger',
        brand: 'Anker',
        modelNumber: 'A2663',
        purchasePrice: 1500,
        sellingPrice: 2200,
        wholesalePrice: 1950,
        currentStock: 2,
        minStockAlert: 5,
        supplierName: 'GadgetBD',
        warrantyPeriod: '6M',
        serialOrImei: '',
        status: 'ACTIVE',
        createdAt: nowMs - 100000,
        updatedAt: nowMs - 100000,
        syncStatus: 'SYNCED',
      },
    ],
    customers: [
      {
        uuid: 'c1',
        name: 'Sohel',
        phone: '01700000000',
        address: 'Dhaka',
        totalPurchase: 4400,
        totalPaid: 3000,
        totalDue: 1400,
        isDefault: false,
        isActive: true,
        createdAt: nowMs - 60000,
        updatedAt: nowMs - 60000,
        syncStatus: 'SYNCED',
      },
    ],
    suppliers: [
      {
        uuid: 'sup1',
        name: 'GadgetBD',
        phone: '01800000000',
        address: 'Motijheel',
        companyName: 'GadgetBD Ltd',
        totalPurchased: 10000,
        totalPaid: 5000,
        totalDue: 5000,
        createdAt: nowMs - 100000,
        updatedAt: nowMs - 100000,
        syncStatus: 'SYNCED',
      },
    ],
    sales: [
      {
        uuid: 's1',
        invoiceNumber: 'INV-1001',
        customerUuid: 'c1',
        customerName: 'Sohel',
        customerPhone: '01700000000',
        subtotal: 4400,
        discountAmount: 0,
        grandTotal: 4400,
        paidAmount: 3000,
        dueAmount: 1400,
        totalPurchaseCost: 3000,
        grossProfit: 1400,
        paymentMethod: 'CASH',
        customPaymentMethod: '',
        notes: '',
        userId: 'Admin',
        userName: 'Admin',
        saleDate: nowMs - 30000,
        createdAt: nowMs - 30000,
        updatedAt: nowMs - 30000,
        items: [
          {
            uuid: 'si1',
            saleUuid: 's1',
            productUuid: 'p1',
            productName: 'Anker 65W GaN',
            sku: 'ANK-65',
            quantity: 2,
            unitPrice: 2200,
            purchasePrice: 1500,
            discount: 0,
            lineTotal: 4400,
            lineProfit: 1400,
            warrantyPeriod: '6M',
            serialOrImei: '',
          },
        ],
        syncStatus: 'SYNCED',
      },
    ],
    payments: [],
    expenses: [
      {
        uuid: 'e1',
        title: 'Shop Electricity',
        category: 'Utilities',
        amount: 300,
        expenseDate: nowMs - 20000,
        paymentMethod: 'CASH',
        customPaymentMethod: '',
        description: '',
        userId: 'Admin',
        createdAt: nowMs - 20000,
        updatedAt: nowMs - 20000,
        syncStatus: 'SYNCED',
      },
    ],
    stockMovements: [],
    cashBook: [
      {
        uuid: 'cb1',
        entryType: 'CASH_IN',
        sourceType: 'SALE',
        referenceUuid: 's1',
        description: 'INV-1001',
        amount: 3000,
        balanceAfter: 8500,
        entryDate: nowMs - 30000,
        userId: 'Admin',
        createdAt: nowMs - 30000,
        syncStatus: 'SYNCED',
      },
    ],
    tallyPersons: [
      {
        uuid: 'tp1',
        name: 'Tariq Mia',
        phone: '01911223344',
        address: 'Motijheel Shop 12, Dhaka',
        photoData: 'data:image/jpeg;base64,/9j/4AAQSkZJRg==',
        notes: 'Market neighbor',
        totalGiven: 1500,
        totalReceived: 500,
        netBalance: 1000,
        lastEntryAt: nowMs - 5000,
        createdAt: nowMs - 50000,
        updatedAt: nowMs - 5000,
        syncStatus: 'SYNCED',
      },
    ],
    tallyEntries: [
      {
        uuid: 'te1',
        personUuid: 'tp1',
        personName: 'Tariq Mia',
        entryType: 'GIVEN',
        amount: 1500,
        purpose: 'নগদ ধার ও চার্জার বাকি',
        notes: '',
        entryDate: nowMs - 40000,
        userId: 'Admin',
        createdAt: nowMs - 40000,
        updatedAt: nowMs - 40000,
        syncStatus: 'SYNCED',
      },
      {
        uuid: 'te2',
        personUuid: 'tp1',
        personName: 'Tariq Mia',
        entryType: 'RECEIVED',
        amount: 500,
        purpose: 'আংশিক পরিশোধ',
        notes: '',
        entryDate: nowMs - 5000,
        userId: 'Admin',
        createdAt: nowMs - 5000,
        updatedAt: nowMs - 5000,
        syncStatus: 'SYNCED',
      },
    ],
    syncQueue: [],
    settings: {
      shopName: 'MR Shop Electronics',
      shopPhone: '01700000000',
      shopAddress: 'Dhaka',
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
    },
  };
}

test('computeTallyEntriesWithBalance orders newest-first with exact chronological running balance', () => {
  const nowMs = Date.now();
  const state = sampleState(nowMs);
  const rows = computeTallyEntriesWithBalance(state.tallyEntries, 'tp1');
  assert.equal(rows.length, 2);
  assert.equal(rows[0].entry.uuid, 'te2');
  assert.equal(rows[0].runningBalance, 1000);
  assert.equal(rows[1].entry.uuid, 'te1');
  assert.equal(rows[1].runningBalance, 1500);
  assert.equal(rows[1].entry.purpose, 'নগদ ধার ও চার্জার বাকি');
});

test('buildBusinessContext computes accurate live sales, net profit, dues, stock, and tally context', () => {
  const nowMs = Date.now();
  const summary = buildBusinessContext(sampleState(nowMs), nowMs);

  assert.equal(summary.todaySalesTotal, 4400);
  assert.equal(summary.todayNetProfit, 1100);
  assert.equal(summary.totalCustomerDue, 1400);
  assert.equal(summary.tallyNetReceivable, 1000);
  assert.equal(summary.lowStockCount, 1);

  assert.match(summary.promptContext, /Anker 65W GaN/);
  assert.match(summary.promptContext, /Tariq Mia/);
  assert.match(summary.promptContext, /Motijheel Shop 12, Dhaka/);
  assert.match(summary.promptContext, /নগদ ধার ও চার্জার বাকি/);
  assert.match(summary.promptContext, /8,500/);
});

test('parsePlainBackupJson extracts tallyPersons (including address & photoData) and tallyEntries arrays', () => {
  const nowMs = Date.now();
  const state = sampleState(nowMs);
  const json = JSON.stringify({ schemaVersion: 2, data: state });
  const parsed = parsePlainBackupJson(json);

  assert.equal(parsed.tallyPersons?.length, 1);
  assert.equal(parsed.tallyPersons?.[0].address, 'Motijheel Shop 12, Dhaka');
  assert.equal(parsed.tallyPersons?.[0].photoData, 'data:image/jpeg;base64,/9j/4AAQSkZJRg==');
  assert.equal(parsed.tallyEntries?.length, 2);
  assert.equal(parsed.tallyEntries?.[0].purpose, 'নগদ ধার ও চার্জার বাকি');
});

test('parseGeminiSseLine extracts Bengali streaming text and detects App Check errors', () => {
  const sampleSse =
    'data: {"candidates":[{"content":{"parts":[{"text":"আজকের নিট লাভ ৳১,১০০।"}]}}]}';
  assert.equal(parseGeminiSseLine(sampleSse), 'আজকের নিট লাভ ৳১,১০০।');
  assert.equal(parseGeminiSseLine('data: [DONE]'), '');
  assert.equal(
    isAppCheckOrAuthError(
      new Error('[401 Unauthorized] Firebase App Check token is invalid.')
    ),
    true
  );
  assert.equal(isAppCheckOrAuthError(new AiSetupRequiredError('setup needed')), true);
  assert.equal(
    isModelFallbackEligibleError(
      new Error('[404] This model models/gemini-2.5-flash is no longer available to new users.')
    ),
    true
  );
  assert.equal(isModelFallbackEligibleError(new Error('[429] Resource exhausted')), true);
  assert.equal(isModelFallbackEligibleError(new Error('[400] API key not valid')), false);
});

test('barcodeMatch normalizes control chars and matches UPC-A/EAN-13/SKU/JSON QR codes', () => {
  const products = [
    {
      ...sampleState(Date.now()).products[0],
      barcode: '012345678905',
      sku: 'ANK-65',
      serialOrImei: 'SN-7788',
      status: 'ACTIVE',
    },
    {
      ...sampleState(Date.now()).products[0],
      uuid: 'p2',
      name: 'Old Cable',
      barcode: '9998887776661',
      sku: 'OLD-1',
      status: 'INACTIVE',
    },
  ];

  assert.equal(normalizeBarcodeInput('\u0002012345678905\r\n'), '012345678905');
  assert.ok(extractScanCandidates('012345678905').includes('0012345678905'));
  assert.equal(findProductByScan(products, '\u00020012345678905\n')?.uuid, 'p1');
  assert.equal(findProductByScan(products, 'ank-65')?.uuid, 'p1');
  assert.equal(findProductByScan(products, 'sn-7788')?.uuid, 'p1');
  assert.equal(findProductByScan(products, '{"barcode":"012345678905"}')?.uuid, 'p1');
  assert.equal(findProductByScan(products, '9998887776661', true), undefined);
  assert.equal(findProductByScan(products, '9998887776661', false)?.uuid, 'p2');
});

test('v1.6.0 barcode candidate matching ignores promo QR URL when matching stored spaced/hyphenated EAN-13', () => {
  const products = [
    {
      ...sampleState(Date.now()).products[0],
      uuid: 'vaseline-1',
      name: 'Vaseline Healthy Bright 100ml',
      barcode: '8 941102 461868',
      sku: 'VAS-100',
      status: 'ACTIVE',
    },
  ];
  const matched = findProductByScanCandidates(
    products,
    ['https://unilever.com/promo', '8941102461868'],
    true
  );
  assert.equal(matched?.uuid, 'vaseline-1');
  assert.equal(findProductByScan(products, '894-1102-461868', true)?.uuid, 'vaseline-1');
});

test('v1.6.0 cloud merge applies newer SETTINGS (logo, Facebook URL, invoiceLanguage) and respects timestamps', () => {
  const nowMs = Date.now();
  const base = sampleState(nowMs);
  base.settings.settingsUpdatedAt = 5000;

  const staleDoc = {
    id: 'shop_profile_settings',
    data: {
      entityType: 'SETTINGS',
      entityUuid: 'shop_profile_settings',
      operation: 'UPSERT',
      sourceDevice: 'Android_phone',
      payloadSummary: JSON.stringify({
        shopName: 'Old Name',
        shopLogoData: 'data:image/png;base64,OLD',
        facebookPageUrl: 'https://fb.com/old',
        invoiceLanguage: 'en',
        updatedAt: 3000,
      }),
    },
  };
  const resStale = mergeCloudDocsIntoState(base, [staleDoc], 'uid1');
  assert.equal(resStale.appliedCount, 0);
  assert.equal(resStale.merged.settings.shopName, 'MR Shop Electronics');

  const newerDoc = {
    id: 'shop_profile_settings',
    data: {
      entityType: 'SETTINGS',
      entityUuid: 'shop_profile_settings',
      operation: 'UPSERT',
      sourceDevice: 'Android_phone',
      payloadSummary: JSON.stringify({
        shopName: 'MR Shop Official',
        shopLogoData: 'data:image/png;base64,NEWLOGO',
        facebookPageUrl: 'https://facebook.com/mrshopofficial',
        invoiceLanguage: 'en',
        updatedAt: 9000,
      }),
    },
  };
  const resNew = mergeCloudDocsIntoState(base, [newerDoc], 'uid1');
  assert.equal(resNew.appliedCount, 1);
  assert.equal(resNew.merged.settings.shopName, 'MR Shop Official');
  assert.equal(resNew.merged.settings.shopLogoData, 'data:image/png;base64,NEWLOGO');
  assert.equal(resNew.merged.settings.facebookPageUrl, 'https://facebook.com/mrshopofficial');
  assert.equal(resNew.merged.settings.invoiceLanguage, 'en');
});

test('v1.6.0 invoice localization renders full Bangla or English customer & payment labels', () => {
  assert.equal(localizeInvoiceCustomerName('সাধারণ ক্রেতা (Walk-in)', 'bn'), 'সাধারণ ক্রেতা');
  assert.equal(localizeInvoiceCustomerName('সাধারণ ক্রেতা (Walk-in)', 'en'), 'Walk-in Customer');
  assert.equal(localizeInvoiceCustomerName('সাধারন কাষ্টমার', 'bn'), 'সাধারণ ক্রেতা');
  assert.equal(localizeInvoiceCustomerName('সাধারন কাষ্টমার', 'en'), 'Walk-in Customer');
  assert.equal(localizeInvoiceCustomerName('সাধারন ক্রেতা', 'en'), 'Walk-in Customer');
  assert.equal(localizeInvoiceCustomerName('', 'bn'), 'সাধারণ ক্রেতা');
  assert.equal(localizeInvoiceCustomerName('', 'en'), 'Walk-in Customer');
  assert.equal(localizeInvoiceCustomerName('Karim Electronics', 'en'), 'Karim Electronics');
  assert.equal(localizePaymentMethod('CASH', '', 'bn'), 'ক্যাশ');
  assert.equal(localizePaymentMethod('CASH', '', 'en'), 'Cash');
  assert.equal(localizePaymentMethod('NAGAD', '', 'bn'), 'নগদ');
  assert.equal(localizePaymentMethod('NAGAD', '', 'en'), 'Nagad');
  assert.equal(localizePaymentMethod('BKASH', '', 'bn'), 'বিকাশ');
  assert.equal(localizePaymentMethod('BKASH', '', 'en'), 'bKash');
  assert.equal(localizePaymentMethod('BANK_TRANSFER', '', 'bn'), 'ব্যাংক');
  assert.equal(localizePaymentMethod('ROCKET', '', 'bn'), 'রকেট');
});

test('v1.7.0 passwordHash and accountAuth handle login, password change, PIN login, and staff CRUD', async () => {
  const hash = await hashPassword('Secret@123');
  assert.equal(hash.includes(':'), true);
  assert.equal(await verifyPassword('Secret@123', hash), true);
  assert.equal(await verifyPassword('WrongPass', hash), false);

  const admin = await createDefaultAdminAccount();
  assert.equal(admin.username, 'admin');
  assert.equal(admin.mustChangePassword, true);

  const loginOk = await authenticateByPassword([admin], 'ADMIN', 'ChangeMe123!');
  assert.equal(loginOk.ok, true);
  const loginBad = await authenticateByPassword([admin], 'admin', 'badpass');
  assert.deepEqual(loginBad, { ok: false, error: 'INVALID' });

  const shortPinRes = await updateAccountPassword(
    [admin],
    admin.uuid,
    'ChangeMe123!',
    'NewAdmin@2026',
    '4321'
  );
  assert.deepEqual(shortPinRes, { ok: false, error: 'INVALID_PIN_FORMAT' });

  const pwChangeRes = await updateAccountPassword(
    [admin],
    admin.uuid,
    'ChangeMe123!',
    'NewAdmin@2026',
    '432100'
  );
  assert.equal(pwChangeRes.ok, true);
  if (!pwChangeRes.ok) throw new Error('Expected password change to succeed');
  assert.equal(pwChangeRes.updated?.mustChangePassword, false);

  const pinLoginOk = await authenticateByPin(pwChangeRes.accounts, 'admin', '432100');
  assert.equal(pinLoginOk.ok, true);

  const badStaffPin = await upsertStaffAccountList(
    pwChangeRes.accounts,
    admin.uuid,
    {
      username: 'cashier1',
      fullName: 'Karim Cashier',
      role: 'CASHIER',
      password: 'StaffPass99',
      pin: '1122',
      isActive: true,
    },
    () => 'staff-1'
  );
  assert.deepEqual(badStaffPin, { ok: false, error: 'INVALID_PIN_FORMAT' });

  const addStaffRes = await upsertStaffAccountList(
    pwChangeRes.accounts,
    admin.uuid,
    {
      username: 'cashier1',
      fullName: 'Karim Cashier',
      role: 'CASHIER',
      password: 'StaffPass99',
      pin: '112233',
      isActive: true,
    },
    () => 'staff-1'
  );
  assert.equal(addStaffRes.ok, true);
  if (!addStaffRes.ok) throw new Error('Expected staff creation to succeed');
  assert.equal(addStaffRes.accounts.length, 2);

  const disableSelf = await upsertStaffAccountList(
    addStaffRes.accounts,
    admin.uuid,
    {
      uuid: admin.uuid,
      username: 'admin',
      fullName: 'Shop Administrator',
      role: 'ADMINISTRATOR',
      isActive: false,
    },
    () => 'unused'
  );
  assert.deepEqual(disableSelf, { ok: false, error: 'CANNOT_DISABLE_SELF' });

  const deleteSelf = removeStaffAccountFromList(addStaffRes.accounts, admin.uuid, admin.uuid);
  assert.deepEqual(deleteSelf, { ok: false, error: 'CANNOT_DELETE_SELF' });

  const deleteStaff = removeStaffAccountFromList(addStaffRes.accounts, admin.uuid, 'staff-1');
  assert.equal(deleteStaff.ok, true);
  if (deleteStaff.ok) {
    assert.equal(deleteStaff.accounts.length, 1);
  }
});

test('v1.7.0 Apps Script validation rejects /dev URLs and formats HTTP 401/HTML auth errors', async () => {
  const devRes = await pingAppsScript('https://script.google.com/macros/s/abc/dev', '');
  assert.equal(devRes.success, false);
  assert.match(devRes.message, /\/exec/);

  assert.match(formatSheetsHttpError(401, ''), /401/);
  assert.match(formatSheetsHttpError(200, '<!doctype html><html>Sign in</html>'), /401|Anyone/);
});

test('v1.8.0 event-driven sync skips idle polls when nothing changed and pushes immediately on change while online', () => {
  const baseInput = {
    loaded: true,
    isOnline: true,
    hasFirebaseUser: true,
    hasSheetsUrl: false,
    pendingCount: 0,
    forceManualSync: false,
    lastCloudSyncAt: 1_760_000_000_000,
  };

  // Idle & already synced -> zero sync work
  assert.deepEqual(decideAutoSync(baseInput), {
    shouldPush: false,
    shouldPull: false,
    shouldRun: false,
  });

  // Offline with pending edits -> wait until online
  assert.deepEqual(decideAutoSync({ ...baseInput, isOnline: false, pendingCount: 3 }), {
    shouldPush: false,
    shouldPull: false,
    shouldRun: false,
  });

  // Online with local change -> immediate delta push only
  assert.deepEqual(decideAutoSync({ ...baseInput, pendingCount: 2 }), {
    shouldPush: true,
    shouldPull: false,
    shouldRun: true,
  });

  // First-time bootstrap -> pull initial snapshot
  assert.deepEqual(decideAutoSync({ ...baseInput, lastCloudSyncAt: 0 }), {
    shouldPush: false,
    shouldPull: true,
    shouldRun: true,
  });

  // Manual sync button -> explicit check
  assert.deepEqual(decideAutoSync({ ...baseInput, forceManualSync: true }), {
    shouldPush: false,
    shouldPull: true,
    shouldRun: true,
  });

  // Zero-churn merge preserves exact state object identity when nothing newer arrives
  const state = sampleState(Date.now());
  state.settings.settingsUpdatedAt = 50000;
  const staleSnap = [
    {
      id: 'p1',
      data: {
        entityType: 'PRODUCTS',
        entityUuid: 'p1',
        operation: 'UPSERT',
        sourceDevice: 'Android_phone',
        payloadSummary: JSON.stringify({
          ...state.products[0],
          updatedAt: state.products[0].updatedAt - 1000,
        }),
      },
    },
  ];
  const merged = mergeCloudDocsIntoState(state, staleSnap, 'uid1');
  assert.equal(merged.appliedCount, 0);
  assert.equal(merged.merged, state);
});

test('v1.9.1 payment method localization handles cross-platform aliases cleanly', () => {
  assert.equal(localizePaymentMethod('CASH', '', 'bn'), 'ক্যাশ');
  assert.equal(localizePaymentMethod('CASH', '', 'en'), 'Cash');
  assert.equal(localizePaymentMethod('NAGAD', '', 'bn'), 'নগদ');
  assert.equal(localizePaymentMethod('NAGAD', '', 'en'), 'Nagad');
  assert.equal(localizePaymentMethod('BANK', '', 'bn'), 'ব্যাংক');
  assert.equal(localizePaymentMethod('BANK_TRANSFER', '', 'en'), 'Bank');
  assert.equal(localizePaymentMethod('OTHER', '', 'bn'), 'অন্যান্য');
  assert.equal(localizePaymentMethod('CUSTOM', 'Upay', 'bn'), 'Upay');
});

test('v1.9.4 resolveGoogleLoginAccount resolves owner/email accounts cleanly', async () => {
  const defaultAdmin = await createDefaultAdminAccount();
  const res = resolveGoogleLoginAccount([defaultAdmin], {
    uid: 'fb-uid-1',
    email: 'owner@example.com',
    displayName: 'Developer Mostafiz',
  });
  assert.equal(res.ok, true);
  if (res.ok) {
    assert.equal(res.account.username, 'admin');
    assert.equal(res.account.fullName, 'Developer Mostafiz');
    assert.equal(res.account.mustChangePassword, false);
  }

  const disabledEmailAcct = {
    ...defaultAdmin,
    uuid: 'staff-disabled',
    username: 'disabled@example.com',
    isActive: false,
  };
  const blocked = resolveGoogleLoginAccount([defaultAdmin, disabledEmailAcct], {
    uid: 'fb-uid-2',
    email: 'disabled@example.com',
    displayName: 'Blocked Staff',
  });
  assert.equal(blocked.ok, false);
  if (!blocked.ok) {
    assert.equal(blocked.error, 'DISABLED');
  }
});

test('v1.9.6 resolvePinResetTargetAccount rejects unrelated Gmail and preserves legacy PIN verification', async () => {
  const legacyHash = await sha256HexSafe('mrshop_pin_v1:2580');
  assert.equal(await verifyPinFlexible('2580', legacyHash), true);
  assert.equal(await verifyPinFlexible('9999', legacyHash), false);

  const defaultAdmin = await createDefaultAdminAccount();
  const ownerAcct = { ...defaultAdmin, email: 'owner@example.com' };
  const staffAcct = {
    ...defaultAdmin,
    uuid: 'staff-gmail',
    username: 'staff@example.com',
    email: 'staff@example.com',
    role: 'SALES_STAFF',
  };

  assert.equal(
    resolvePinResetTargetAccount([ownerAcct, staffAcct], null, 'stranger@example.com', 'owner@example.com'),
    undefined
  );
  assert.equal(
    resolvePinResetTargetAccount([ownerAcct, staffAcct], null, 'STAFF@example.com', 'owner@example.com')?.uuid,
    'staff-gmail'
  );
  assert.equal(
    resolvePinResetTargetAccount([ownerAcct, staffAcct], staffAcct.uuid, 'owner@example.com', 'owner@example.com'),
    undefined
  );
});


