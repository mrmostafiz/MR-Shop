import test from 'node:test';
import assert from 'node:assert/strict';
import { hashPin, isValidPinFormat, sha256HexSafe, verifyPinFlexible } from '../src/utils/passwordHash.ts';
import { authenticateByPin, updateAccountPin } from '../src/utils/accountAuth.ts';
import { completedMonthsNeedingReport, computeAuditReport } from '../src/utils/auditCalculations.ts';
import { buildPdfFromJpegPages } from '../src/utils/pdfExportWeb.ts';
import { createScannerStateMachine } from '../src/utils/hardwareScanner.ts';

test('v1.9.6 6-8 digit PIN validation, PBKDF2 hashing, and legacy hash compatibility', async () => {
  assert.equal(isValidPinFormat('1234'), false);
  assert.equal(isValidPinFormat('12345'), false);
  assert.equal(isValidPinFormat('123456'), true);
  assert.equal(isValidPinFormat('12345678'), true);
  assert.equal(isValidPinFormat('123456789'), false);
  assert.equal(isValidPinFormat('12a456'), false);

  const hashed = await hashPin('654321');
  assert.ok(hashed.includes(':'));
  assert.equal(await verifyPinFlexible('654321', hashed), true);
  assert.equal(await verifyPinFlexible('111111', hashed), false);

  const legacyV1 = await sha256HexSafe('mrshop_pin_v1:246810');
  assert.equal(await verifyPinFlexible('246810', legacyV1), true);

  const rawHex = await sha256HexSafe('987654');
  assert.equal(await verifyPinFlexible('987654', rawHex), true);
});

test('v1.9.6 updateAccountPin and authenticateByPin enforce 6-8 digits and match cleanly', async () => {
  const accounts = [
    {
      uuid: 'acct-1',
      username: 'owner@gmail.com',
      email: 'owner@gmail.com',
      fullName: 'Owner',
      role: 'ADMINISTRATOR',
      passwordHash: '',
      pinHash: await hashPin('112233'),
      mustChangePassword: false,
      isActive: true,
      createdAt: 1000,
      updatedAt: 1000,
    },
  ];

  const badFormat = await updateAccountPin(accounts, 'acct-1', '112233', '1234', false);
  assert.equal(badFormat.ok, false);
  assert.equal(badFormat.error, 'INVALID_PIN_FORMAT');

  const updated = await updateAccountPin(accounts, 'acct-1', '112233', '778899', false);
  assert.equal(updated.ok, true);

  const authByEmail = await authenticateByPin(updated.accounts, 'owner@gmail.com', '778899');
  assert.equal(authByEmail.ok, true);

  const authByPinOnly = await authenticateByPin(updated.accounts, '', '778899');
  assert.equal(authByPinOnly.ok, true);
});

test('v1.9.6 computeAuditReport includes stocked products only and calculates total purchase value & profit', () => {
  const startMs = 1_700_000_000_000;
  const endMs = 1_700_100_000_000;
  const report = computeAuditReport({
    products: [
      {
        uuid: 'p1',
        name: 'Router AC',
        sku: 'R1',
        barcode: '',
        category: '',
        brand: '',
        modelNumber: '',
        purchasePrice: 1500,
        sellingPrice: 2000,
        wholesalePrice: 1850,
        currentStock: 4,
        minStockAlert: 2,
        supplierName: '',
        warrantyPeriod: '',
        status: 'ACTIVE',
        createdAt: 1,
        updatedAt: 1,
        syncStatus: 'SYNCED',
      },
      {
        uuid: 'p2',
        name: 'Sold Out Hub',
        sku: 'H0',
        barcode: '',
        category: '',
        brand: '',
        modelNumber: '',
        purchasePrice: 900,
        sellingPrice: 1200,
        wholesalePrice: 1100,
        currentStock: 0,
        minStockAlert: 2,
        supplierName: '',
        warrantyPeriod: '',
        status: 'ACTIVE',
        createdAt: 1,
        updatedAt: 1,
        syncStatus: 'SYNCED',
      },
    ],
    sales: [
      {
        uuid: 's1',
        invoiceNumber: 'INV-1',
        customerUuid: '',
        customerName: 'Walk-in',
        customerPhone: '',
        subtotal: 4000,
        discountAmount: 0,
        grandTotal: 4000,
        paidAmount: 4000,
        dueAmount: 0,
        totalPurchaseCost: 3000,
        grossProfit: 1000,
        paymentMethod: 'CASH',
        customPaymentMethod: '',
        notes: '',
        userId: 'Owner',
        saleDate: startMs + 5000,
        createdAt: startMs + 5000,
        updatedAt: startMs + 5000,
        syncStatus: 'SYNCED',
      },
    ],
    stockMovements: [
      {
        uuid: 'm1',
        productUuid: 'p1',
        productName: 'Router AC',
        movementType: 'PURCHASE',
        quantityDelta: 4,
        stockBefore: 0,
        stockAfter: 4,
        unitCost: 1500,
        referenceUuid: '',
        notes: '',
        userId: 'Owner',
        createdAt: startMs + 1000,
        syncStatus: 'SYNCED',
      },
    ],
    expenses: [
      {
        uuid: 'e1',
        title: 'Electricity',
        category: 'Utility',
        amount: 250,
        expenseDate: startMs + 2000,
        paymentMethod: 'CASH',
        customPaymentMethod: '',
        description: '',
        userId: 'Owner',
        createdAt: startMs + 2000,
        updatedAt: startMs + 2000,
        syncStatus: 'SYNCED',
      },
    ],
    startMs,
    endMs,
  });

  assert.equal(report.stockedRows.length, 1);
  assert.equal(report.totalStockUnits, 4);
  assert.equal(report.totalStockPurchaseValue, 6000);
  assert.equal(report.totalSales, 4000);
  assert.equal(report.totalPurchases, 6000);
  assert.equal(report.totalExpenses, 250);
  assert.equal(report.grossProfit, 1000);
  assert.equal(report.netProfit, 750);
});

test('v1.9.6 completedMonthsNeedingReport generates February 2026 Drive folder & PDF filename', () => {
  const nowMs = new Date(2026, 3, 5, 10, 0, 0).getTime(); // Apr 5, 2026
  const earliestMs = new Date(2026, 0, 10, 8, 0, 0).getTime(); // Jan 10, 2026
  const periods = completedMonthsNeedingReport({
    nowMs,
    earliestActivityMs: earliestMs,
    uploadedPeriods: ['2026-01'],
  });

  assert.deepEqual(
    periods.map((p) => p.periodKey),
    ['2026-02', '2026-03']
  );
  assert.equal(periods[0].folderName, 'February 2026');
  assert.equal(periods[0].fileName, 'Audit_Report_February_2026.pdf');
});

test('v1.9.6 buildPdfFromJpegPages creates valid %PDF-1.4 document with %%EOF trailer', () => {
  const dummyJpeg = new Uint8Array([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0xff, 0xd9]);
  const pdf = buildPdfFromJpegPages([{ jpegBytes: dummyJpeg, widthPx: 1190, heightPx: 1684 }]);
  const ascii = Buffer.from(pdf).toString('latin1');
  assert.ok(ascii.startsWith('%PDF-1.4\n'));
  assert.ok(ascii.includes('/MediaBox [0 0 595 842]'));
  assert.ok(ascii.includes('/Filter /DCTDecode'));
  assert.ok(ascii.trimEnd().endsWith('%%EOF'));
});

test('v1.9.6 createScannerStateMachine accepts rapid HID burst and ignores slow human typing', () => {
  const detected = [];
  const sm = createScannerStateMachine({
    maxInterKeyMs: 50,
    minLength: 3,
    onBarcode: (code) => detected.push(code),
  });

  // Slow typing (120ms apart) gets reset when Enter arrives or between keys
  sm.feed({ key: '1', timestampMs: 100 });
  sm.feed({ key: '2', timestampMs: 220 });
  sm.feed({ key: 'Enter', timestampMs: 340 });
  assert.deepEqual(detected, []);

  // Fast USB/Bluetooth scanner burst (~10ms apart)
  '890123456'.split('').forEach((ch, idx) => {
    sm.feed({ key: ch, timestampMs: 1000 + idx * 10 });
  });
  sm.feed({ key: 'Enter', timestampMs: 1100 });
  assert.deepEqual(detected, ['890123456']);
});
