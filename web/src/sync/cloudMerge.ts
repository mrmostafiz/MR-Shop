import type { ShopState } from '../types';

export interface CloudRecordSnapshot {
  id: string;
  data: Record<string, unknown>;
}

const DEVICE_ID_STORAGE_KEY = 'mr_shop_web_device_id';

export function getWebDeviceId(): string {
  const isDesktop =
    typeof window !== 'undefined' &&
    Boolean((window as unknown as { mrShopDesktop?: { isDesktop?: boolean } }).mrShopDesktop?.isDesktop);
  try {
    if (typeof localStorage !== 'undefined') {
      const existing = localStorage.getItem(DEVICE_ID_STORAGE_KEY);
      if (existing && existing.trim()) return existing.trim();
      const prefix = isDesktop ? 'Desktop_' : 'Web_';
      const id =
        prefix +
        (typeof crypto !== 'undefined' && crypto.randomUUID
          ? crypto.randomUUID().replace(/-/g, '').slice(0, 12)
          : Date.now().toString(36));
      localStorage.setItem(DEVICE_ID_STORAGE_KEY, id);
      return id;
    }
  } catch {
    // ignore storage access errors
  }
  return isDesktop ? 'Desktop_pc' : 'Web_browser';
}

function entityOrder(entityType: string): number {
  switch (entityType) {
    case 'PRODUCTS':
    case 'CUSTOMERS':
    case 'SUPPLIERS':
    case 'TALLY_PERSONS':
      return 0;
    case 'SALES':
    case 'EXPENSES':
      return 1;
    case 'SALE_ITEMS':
    case 'PAYMENTS':
    case 'STOCK_HISTORY':
    case 'CASH_BOOK':
    case 'TALLY_ENTRIES':
      return 2;
    default:
      return 3;
  }
}

function readServerMs(rawUpdatedAt: unknown): number {
  if (rawUpdatedAt && typeof (rawUpdatedAt as { toMillis?: unknown }).toMillis === 'function') {
    return (rawUpdatedAt as { toMillis: () => number }).toMillis();
  }
  return 0;
}

export interface AutoSyncDecisionInput {
  loaded: boolean;
  isOnline: boolean;
  hasFirebaseUser: boolean;
  hasSheetsUrl: boolean;
  pendingCount: number;
  forceManualSync: boolean;
  lastCloudSyncAt: number;
  cloudDeviceStatus?: string;
}

export interface AutoSyncDecision {
  shouldPush: boolean;
  shouldPull: boolean;
  shouldRun: boolean;
}

/**
 * Event-driven sync policy:
 * - Nothing changed & already initialized => zero push, zero pull.
 * - Pending local changes while online => immediate push.
 * - Manual sync or first-ever cloud bootstrap (lastCloudSyncAt === 0) => pull remote state.
 * - BLOCKED / REVOKED / PENDING cloud access => block cloud sync completely.
 */
export function decideAutoSync(input: AutoSyncDecisionInput): AutoSyncDecision {
  const blocked =
    input.cloudDeviceStatus === 'BLOCKED' ||
    input.cloudDeviceStatus === 'REVOKED' ||
    input.cloudDeviceStatus === 'PENDING';
  if (!input.loaded || !input.isOnline || blocked) {
    return { shouldPush: false, shouldPull: false, shouldRun: false };
  }
  const hasBackend = input.hasFirebaseUser || input.hasSheetsUrl;
  const shouldPush = hasBackend && input.pendingCount > 0;
  const shouldPull =
    input.hasFirebaseUser && (input.forceManualSync || input.lastCloudSyncAt === 0);
  return {
    shouldPush,
    shouldPull,
    shouldRun: shouldPush || shouldPull,
  };
}

/**
 * Pure merge helper used by both initial catch-up pull and real-time onSnapshot deltas.
 * - Ignores self-echoes matching this browser's device ID
 * - Protects locally pending unsynced entities in syncQueue
 * - Deduplicates default Walk-In customers across Android & Web
 * - Resolves clock skew via Math.max(payload.updatedAt, serverTimestamp)
 */
export function mergeCloudDocsIntoState(
  current: ShopState,
  docs: CloudRecordSnapshot[],
  uidFallback = 'cloud',
  onKnownDocId?: (id: string) => void
): {
  merged: ShopState;
  appliedCount: number;
} {
  if (docs.length === 0) return { merged: current, appliedCount: 0 };

  const selfDeviceId = getWebDeviceId();
  const pendingEntityUuids = new Set(
    current.syncQueue.filter((ev) => ev.status !== 'SYNCED').map((ev) => ev.entityUuid)
  );

  const productsMap = new Map(current.products.map((p) => [p.uuid, p]));
  const customersMap = new Map(current.customers.map((c) => [c.uuid, c]));
  const suppliersMap = new Map(current.suppliers.map((s) => [s.uuid, s]));
  const expensesMap = new Map(current.expenses.map((e) => [e.uuid, e]));
  const salesMap = new Map(current.sales.map((s) => [s.uuid, s]));
  const paymentsMap = new Map(current.payments.map((p) => [p.uuid, p]));
  const stockMap = new Map(current.stockMovements.map((m) => [m.uuid, m]));
  const cashMap = new Map(current.cashBook.map((c) => [c.uuid, c]));
  const tallyPersonsMap = new Map(current.tallyPersons.map((p) => [p.uuid, p]));
  const tallyEntriesMap = new Map(current.tallyEntries.map((e) => [e.uuid, e]));
  const touchedTallyPersons = new Set<string>();
  let nextSettings = current.settings;

  const sortedDocs = [...docs]
    .filter((d) => String(d.data.sourceDevice ?? '') !== selfDeviceId)
    .sort((a, b) => entityOrder(String(a.data.entityType || '')) - entityOrder(String(b.data.entityType || '')));

  let appliedCount = 0;
  for (const d of sortedDocs) {
    onKnownDocId?.(d.id);
    const data = d.data;
    const entityType = String(data.entityType || '');
    const op = String(data.operation || 'UPSERT');
    const entityUuid = String(data.entityUuid || d.id);
    if (!entityUuid || pendingEntityUuids.has(entityUuid)) continue;

    let payload: Record<string, unknown> = {};
    try {
      payload = JSON.parse(String(data.payloadSummary || '{}')) as Record<string, unknown>;
    } catch {
      continue;
    }

    const serverMs = readServerMs(data.updatedAt);
    const payloadUpdatedMs = Number(payload.updatedAt ?? 0);
    const effectiveUpdatedAt = Math.max(payloadUpdatedMs, serverMs) || Date.now();

    if (entityType === 'PRODUCTS') {
      if (op === 'DELETE') {
        if (productsMap.delete(entityUuid)) appliedCount++;
      } else {
        const existing = productsMap.get(entityUuid);
        if (!existing || effectiveUpdatedAt > existing.updatedAt) {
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
            status: payload.status === 'INACTIVE' ? 'INACTIVE' : 'ACTIVE',
            createdAt: existing?.createdAt ?? Number(payload.createdAt ?? effectiveUpdatedAt),
            updatedAt: effectiveUpdatedAt,
            syncStatus: 'SYNCED',
          });
          appliedCount++;
        }
      }
    } else if (entityType === 'CUSTOMERS') {
      const incomingIsDefault =
        Boolean(payload.isDefault) || entityUuid === 'walkin-default-customer';
      const existingByUuid = customersMap.get(entityUuid);
      const existingDefault = incomingIsDefault
        ? Array.from(customersMap.values()).find((c) => c.isDefault)
        : undefined;
      const targetExisting = existingByUuid ?? existingDefault;
      const targetKey = targetExisting?.uuid ?? entityUuid;

      if (op === 'DELETE') {
        if (targetExisting && !targetExisting.isDefault) {
          customersMap.delete(targetKey);
          appliedCount++;
        }
      } else if (!targetExisting || effectiveUpdatedAt > targetExisting.updatedAt) {
        customersMap.set(targetKey, {
          uuid: targetKey,
          name: String(payload.name ?? targetExisting?.name ?? 'Customer'),
          phone: String(payload.phone ?? targetExisting?.phone ?? ''),
          address: String(payload.address ?? targetExisting?.address ?? ''),
          totalPurchase: Number(payload.totalPurchase ?? targetExisting?.totalPurchase ?? 0),
          totalPaid: Number(payload.totalPaid ?? targetExisting?.totalPaid ?? 0),
          totalDue: Number(payload.totalDue ?? targetExisting?.totalDue ?? 0),
          isDefault: Boolean(targetExisting?.isDefault || incomingIsDefault),
          isActive: payload.isActive !== false,
          createdAt: targetExisting?.createdAt ?? Number(payload.createdAt ?? effectiveUpdatedAt),
          updatedAt: effectiveUpdatedAt,
          syncStatus: 'SYNCED',
        });
        appliedCount++;
      }
    } else if (entityType === 'SUPPLIERS') {
      if (op === 'DELETE') {
        if (suppliersMap.delete(entityUuid)) appliedCount++;
      } else {
        const existing = suppliersMap.get(entityUuid);
        if (!existing || effectiveUpdatedAt > existing.updatedAt) {
          suppliersMap.set(entityUuid, {
            uuid: entityUuid,
            name: String(payload.name ?? existing?.name ?? 'Supplier'),
            phone: String(payload.phone ?? existing?.phone ?? ''),
            address: String(payload.address ?? existing?.address ?? ''),
            companyName: String(payload.companyName ?? existing?.companyName ?? ''),
            totalPurchased: Number(payload.totalPurchased ?? existing?.totalPurchased ?? 0),
            totalPaid: Number(payload.totalPaid ?? existing?.totalPaid ?? 0),
            totalDue: Number(payload.totalDue ?? existing?.totalDue ?? 0),
            createdAt: existing?.createdAt ?? Number(payload.createdAt ?? effectiveUpdatedAt),
            updatedAt: effectiveUpdatedAt,
            syncStatus: 'SYNCED',
          });
          appliedCount++;
        }
      }
    } else if (entityType === 'EXPENSES') {
      if (op === 'DELETE') {
        if (expensesMap.delete(entityUuid)) appliedCount++;
      } else {
        const existing = expensesMap.get(entityUuid);
        if (!existing || effectiveUpdatedAt > existing.updatedAt) {
          expensesMap.set(entityUuid, {
            uuid: entityUuid,
            title: String(payload.title ?? existing?.title ?? 'Expense'),
            category: String(payload.category ?? existing?.category ?? 'Other'),
            amount: Number(payload.amount ?? existing?.amount ?? 0),
            expenseDate: Number(payload.expenseDate ?? effectiveUpdatedAt),
            paymentMethod: String(payload.paymentMethod ?? existing?.paymentMethod ?? 'CASH'),
            customPaymentMethod: String(payload.customPaymentMethod ?? existing?.customPaymentMethod ?? ''),
            description: String(payload.description ?? existing?.description ?? ''),
            userId: String(payload.userId ?? existing?.userId ?? uidFallback),
            createdAt: existing?.createdAt ?? effectiveUpdatedAt,
            updatedAt: effectiveUpdatedAt,
            syncStatus: 'SYNCED',
          });
          appliedCount++;
        }
      }
    } else if (entityType === 'SALES' && op !== 'DELETE') {
      const existing = salesMap.get(entityUuid);
      if (!existing || effectiveUpdatedAt > existing.updatedAt) {
        salesMap.set(entityUuid, {
          uuid: entityUuid,
          invoiceNumber: String(payload.invoiceNumber ?? existing?.invoiceNumber ?? `INV-${entityUuid.slice(0, 6)}`),
          customerUuid: String(payload.customerUuid ?? existing?.customerUuid ?? ''),
          customerName: String(payload.customerName ?? existing?.customerName ?? 'Walk-in'),
          customerPhone: String(payload.customerPhone ?? existing?.customerPhone ?? ''),
          subtotal: Number(payload.subtotal ?? existing?.subtotal ?? 0),
          discountAmount: Number(payload.discountAmount ?? existing?.discountAmount ?? 0),
          grandTotal: Number(payload.grandTotal ?? existing?.grandTotal ?? 0),
          paidAmount: Number(payload.paidAmount ?? existing?.paidAmount ?? 0),
          dueAmount: Number(payload.dueAmount ?? existing?.dueAmount ?? 0),
          totalPurchaseCost: Number(payload.totalPurchaseCost ?? existing?.totalPurchaseCost ?? 0),
          grossProfit: Number(payload.grossProfit ?? existing?.grossProfit ?? 0),
          paymentMethod: String(payload.paymentMethod ?? existing?.paymentMethod ?? 'CASH'),
          customPaymentMethod: String(payload.customPaymentMethod ?? existing?.customPaymentMethod ?? ''),
          notes: String(payload.notes ?? existing?.notes ?? ''),
          userId: String(payload.userId ?? existing?.userId ?? uidFallback),
          userName: String(payload.userName ?? existing?.userName ?? 'Android'),
          saleDate: existing?.saleDate ?? Number(payload.saleDate ?? effectiveUpdatedAt),
          createdAt: existing?.createdAt ?? Number(payload.createdAt ?? effectiveUpdatedAt),
          updatedAt: effectiveUpdatedAt,
          items: existing?.items ?? [],
          syncStatus: 'SYNCED',
        });
        appliedCount++;
      }
    } else if (entityType === 'SALE_ITEMS' && op !== 'DELETE') {
      const saleUuid = String(payload.saleUuid ?? '');
      const parent = salesMap.get(saleUuid);
      if (parent && !parent.items.some((i) => i.uuid === entityUuid)) {
        parent.items = [
          ...parent.items,
          {
            uuid: entityUuid,
            saleUuid,
            productUuid: String(payload.productUuid ?? ''),
            productName: String(payload.productName ?? 'Product'),
            sku: String(payload.sku ?? ''),
            quantity: Number(payload.quantity ?? 1),
            unitPrice: Number(payload.unitPrice ?? 0),
            purchasePrice: Number(payload.purchasePrice ?? 0),
            discount: Number(payload.discount ?? 0),
            lineTotal: Number(payload.lineTotal ?? 0),
            lineProfit: Number(payload.lineProfit ?? 0),
            warrantyPeriod: String(payload.warrantyPeriod ?? ''),
            serialOrImei: String(payload.serialOrImei ?? ''),
          },
        ];
        appliedCount++;
      }
    } else if (entityType === 'PAYMENTS' && op !== 'DELETE' && !paymentsMap.has(entityUuid)) {
      const paymentDate = Number(payload.paymentDate ?? effectiveUpdatedAt);
      paymentsMap.set(entityUuid, {
        uuid: entityUuid,
        referenceType: String(payload.referenceType ?? 'SALE') as ShopState['payments'][number]['referenceType'],
        referenceUuid: String(payload.referenceUuid ?? ''),
        partyType: String(payload.partyType ?? 'CUSTOMER') as ShopState['payments'][number]['partyType'],
        partyUuid: String(payload.partyUuid ?? ''),
        partyName: String(payload.partyName ?? ''),
        amount: Number(payload.amount ?? 0),
        paymentMethod: String(payload.paymentMethod ?? 'CASH'),
        customPaymentMethod: String(payload.customPaymentMethod ?? ''),
        direction: payload.direction === 'OUT' ? 'OUT' : 'IN',
        notes: String(payload.notes ?? ''),
        userId: String(payload.userId ?? uidFallback),
        paymentDate,
        createdAt: Number(payload.createdAt ?? paymentDate),
        syncStatus: 'SYNCED',
      });
      appliedCount++;
    } else if (entityType === 'STOCK_HISTORY' && op !== 'DELETE' && !stockMap.has(entityUuid)) {
      const createdAt = Number(payload.createdAt ?? effectiveUpdatedAt);
      stockMap.set(entityUuid, {
        uuid: entityUuid,
        productUuid: String(payload.productUuid ?? ''),
        productName: String(payload.productName ?? ''),
        movementType: String(payload.movementType ?? 'ADJUSTMENT') as ShopState['stockMovements'][number]['movementType'],
        quantityDelta: Number(payload.quantityDelta ?? 0),
        stockBefore: Number(payload.stockBefore ?? 0),
        stockAfter: Number(payload.stockAfter ?? 0),
        unitCost: Number(payload.unitCost ?? 0),
        referenceUuid: String(payload.referenceUuid ?? ''),
        notes: String(payload.notes ?? ''),
        userId: String(payload.userId ?? uidFallback),
        createdAt,
        syncStatus: 'SYNCED',
      });
      appliedCount++;
    } else if (entityType === 'CASH_BOOK' && op !== 'DELETE' && !cashMap.has(entityUuid)) {
      const entryDate = Number(payload.entryDate ?? effectiveUpdatedAt);
      const createdAt = Number(payload.createdAt ?? entryDate);
      cashMap.set(entityUuid, {
        uuid: entityUuid,
        entryType: String(payload.entryType ?? 'CASH_IN') as ShopState['cashBook'][number]['entryType'],
        sourceType: String(payload.sourceType ?? 'MANUAL') as ShopState['cashBook'][number]['sourceType'],
        referenceUuid: String(payload.referenceUuid ?? ''),
        description: String(payload.description ?? ''),
        amount: Number(payload.amount ?? 0),
        balanceAfter: Number(payload.balanceAfter ?? 0),
        entryDate,
        userId: String(payload.userId ?? uidFallback),
        createdAt,
        syncStatus: 'SYNCED',
      });
      appliedCount++;
    } else if (entityType === 'TALLY_PERSONS') {
      if (op === 'DELETE') {
        if (tallyPersonsMap.delete(entityUuid)) {
          for (const [entryId, entry] of tallyEntriesMap.entries()) {
            if (entry.personUuid === entityUuid) {
              tallyEntriesMap.delete(entryId);
            }
          }
          appliedCount++;
        }
      } else {
        const existing = tallyPersonsMap.get(entityUuid);
        if (!existing || effectiveUpdatedAt > existing.updatedAt) {
          tallyPersonsMap.set(entityUuid, {
            uuid: entityUuid,
            name: String(payload.name ?? existing?.name ?? 'Person'),
            phone: String(payload.phone ?? existing?.phone ?? ''),
            address: String(payload.address ?? existing?.address ?? ''),
            photoData: String(payload.photoData ?? existing?.photoData ?? ''),
            notes: String(payload.notes ?? existing?.notes ?? ''),
            totalGiven: Number(payload.totalGiven ?? existing?.totalGiven ?? 0),
            totalReceived: Number(payload.totalReceived ?? existing?.totalReceived ?? 0),
            netBalance: Number(payload.netBalance ?? existing?.netBalance ?? 0),
            lastEntryAt: Number(payload.lastEntryAt ?? existing?.lastEntryAt ?? effectiveUpdatedAt),
            createdAt: existing?.createdAt ?? Number(payload.createdAt ?? effectiveUpdatedAt),
            updatedAt: effectiveUpdatedAt,
            syncStatus: 'SYNCED',
          });
          appliedCount++;
        }
      }
    } else if (entityType === 'TALLY_ENTRIES') {
      if (op === 'DELETE') {
        const deleted = tallyEntriesMap.get(entityUuid);
        if (tallyEntriesMap.delete(entityUuid)) {
          if (deleted?.personUuid) touchedTallyPersons.add(deleted.personUuid);
          appliedCount++;
        }
      } else {
        const existing = tallyEntriesMap.get(entityUuid);
        if (!existing || effectiveUpdatedAt > existing.updatedAt) {
          const personUuid = String(payload.personUuid ?? existing?.personUuid ?? '');
          const personName = String(payload.personName ?? existing?.personName ?? 'Person');
          if (personUuid) {
            if (!tallyPersonsMap.has(personUuid)) {
              tallyPersonsMap.set(personUuid, {
                uuid: personUuid,
                name: personName,
                phone: '',
                address: '',
                photoData: '',
                notes: '',
                totalGiven: 0,
                totalReceived: 0,
                netBalance: 0,
                lastEntryAt: Number(payload.entryDate ?? effectiveUpdatedAt),
                createdAt: Number(payload.createdAt ?? effectiveUpdatedAt),
                updatedAt: effectiveUpdatedAt,
                syncStatus: 'SYNCED',
              });
            }
            const entryDate = Number(payload.entryDate ?? effectiveUpdatedAt);
            tallyEntriesMap.set(entityUuid, {
              uuid: entityUuid,
              personUuid,
              personName,
              entryType: payload.entryType === 'RECEIVED' ? 'RECEIVED' : 'GIVEN',
              amount: Number(payload.amount ?? existing?.amount ?? 0),
              purpose: String(payload.purpose ?? existing?.purpose ?? ''),
              notes: String(payload.notes ?? existing?.notes ?? ''),
              entryDate,
              userId: String(payload.userId ?? existing?.userId ?? uidFallback),
              createdAt: existing?.createdAt ?? Number(payload.createdAt ?? entryDate),
              updatedAt: effectiveUpdatedAt,
              syncStatus: 'SYNCED',
            });
            touchedTallyPersons.add(personUuid);
            appliedCount++;
          }
        }
      }
    } else if (entityType === 'SETTINGS' && op !== 'DELETE') {
      if (effectiveUpdatedAt > (nextSettings.settingsUpdatedAt ?? 0)) {
        const logoCandidate =
          typeof payload.shopLogoData === 'string'
            ? payload.shopLogoData
            : typeof payload.shopLogoUri === 'string'
              ? payload.shopLogoUri
              : undefined;
        nextSettings = {
          ...nextSettings,
          shopName:
            typeof payload.shopName === 'string' && payload.shopName.trim()
              ? payload.shopName.trim()
              : nextSettings.shopName,
          shopPhone:
            typeof payload.shopPhone === 'string' ? payload.shopPhone : nextSettings.shopPhone,
          shopAddress:
            typeof payload.shopAddress === 'string' ? payload.shopAddress : nextSettings.shopAddress,
          shopLogoData:
            logoCandidate !== undefined && (logoCandidate === '' || logoCandidate.startsWith('data:image/'))
              ? logoCandidate
              : nextSettings.shopLogoData,
          facebookPageUrl:
            typeof payload.facebookPageUrl === 'string'
              ? payload.facebookPageUrl
              : nextSettings.facebookPageUrl,
          invoiceLanguage:
            payload.invoiceLanguage === 'en'
              ? 'en'
              : payload.invoiceLanguage === 'bn'
                ? 'bn'
                : nextSettings.invoiceLanguage,
          settingsUpdatedAt: effectiveUpdatedAt,
        };
        appliedCount++;
      }
    }
  }

  for (const personUuid of touchedTallyPersons) {
    const person = tallyPersonsMap.get(personUuid);
    if (!person) continue;
    const entries = Array.from(tallyEntriesMap.values()).filter((e) => e.personUuid === personUuid);
    const totalGiven = entries
      .filter((e) => e.entryType === 'GIVEN')
      .reduce((sum, e) => sum + e.amount, 0);
    const totalReceived = entries
      .filter((e) => e.entryType === 'RECEIVED')
      .reduce((sum, e) => sum + e.amount, 0);
    const maxDate = entries.reduce((m, e) => Math.max(m, e.entryDate), 0);
    tallyPersonsMap.set(personUuid, {
      ...person,
      totalGiven,
      totalReceived,
      netBalance: totalGiven - totalReceived,
      lastEntryAt: maxDate > 0 ? maxDate : person.lastEntryAt,
      updatedAt: Math.max(person.updatedAt, maxDate),
    });
  }

  if (appliedCount === 0) {
    return { appliedCount: 0, merged: current };
  }

  return {
    appliedCount,
    merged: {
      ...current,
      products: Array.from(productsMap.values()).sort((a, b) => b.updatedAt - a.updatedAt),
      customers: Array.from(customersMap.values()),
      suppliers: Array.from(suppliersMap.values()),
      expenses: Array.from(expensesMap.values()).sort((a, b) => b.expenseDate - a.expenseDate),
      sales: Array.from(salesMap.values()).sort((a, b) => b.saleDate - a.saleDate),
      payments: Array.from(paymentsMap.values()).sort((a, b) => b.paymentDate - a.paymentDate),
      stockMovements: Array.from(stockMap.values()).sort((a, b) => b.createdAt - a.createdAt),
      cashBook: Array.from(cashMap.values()).sort(
        (a, b) => b.entryDate - a.entryDate || b.createdAt - a.createdAt
      ),
      tallyPersons: Array.from(tallyPersonsMap.values()).sort(
        (a, b) => b.lastEntryAt - a.lastEntryAt || b.updatedAt - a.updatedAt
      ),
      tallyEntries: Array.from(tallyEntriesMap.values()).sort(
        (a, b) => b.entryDate - a.entryDate || b.createdAt - a.createdAt
      ),
      settings: {
        ...nextSettings,
        lastCloudSyncAt: appliedCount > 0 ? Date.now() : nextSettings.lastCloudSyncAt,
      },
    },
  };
}
