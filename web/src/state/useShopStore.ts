import { useCallback, useEffect, useRef, useState } from 'react';
import type { User } from 'firebase/auth';
import { createDefaultState, loadShopState, saveShopState } from '../db/storage';
import {
  decideAutoSync,
  fetchShopRecordsFromFirestore,
  pushSyncQueueToFirestore,
  mergeCloudDocsIntoState,
  subscribeShopRecordsDelta,
  subscribeFirebaseAuth,
  signInWithGoogleWeb,
  firebaseAuth,
} from '../sync/firebase';
import { syncBatchToAppsScript } from '../sync/appsScript';
import type {
  AccountRole,
  CashBookEntry,
  Customer,
  EntityType,
  Expense,
  LanguageCode,
  Payment,
  Product,
  Sale,
  SaleItem,
  ShopAccount,
  ShopSettings,
  ShopState,
  StockMovement,
  Supplier,
  SyncQueueEvent,
  TallyEntry,
  TallyPerson,
} from '../types';
import {
  authenticateByPassword,
  authenticateByPin,
  removeStaffAccountFromList,
  resolveGoogleLoginAccount,
  updateAccountPassword,
  upsertStaffAccountList,
} from '../utils/accountAuth';

const SESSION_USER_KEY = 'mr_shop_session_user_uuid';
const REMEMBER_USER_KEY = 'mr_shop_remember_user_uuid';

function uid(): string {
  return crypto.randomUUID ? crypto.randomUUID() : `${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

function enqueueEvent(
  queue: SyncQueueEvent[],
  entityType: EntityType,
  entityUuid: string,
  operation: 'UPSERT' | 'DELETE',
  payload: unknown,
  userId: string
): SyncQueueEvent[] {
  const now = Date.now();
  const payloadJson = JSON.stringify(payload);
  const existingIdx = queue.findIndex(
    (q) => q.status !== 'SYNCED' && q.entityType === entityType && q.entityUuid === entityUuid
  );
  if (existingIdx >= 0) {
    return queue.map((q, idx) =>
      idx === existingIdx
        ? {
            ...q,
            operation,
            payloadJson,
            status: 'PENDING',
            lastError: '',
            updatedAt: now,
          }
        : q
    );
  }
  return [
    ...queue,
    {
      eventUuid: uid(),
      entityType,
      entityUuid,
      operation,
      payloadJson,
      userId,
      status: 'PENDING',
      retryCount: 0,
      lastError: '',
      createdAt: now,
      updatedAt: now,
    },
  ];
}

function markEntitiesSynced(prev: ShopState, syncedEntityUuids: Set<string>): ShopState {
  if (syncedEntityUuids.size === 0) return prev;
  return {
    ...prev,
    products: prev.products.map((p) => (syncedEntityUuids.has(p.uuid) ? { ...p, syncStatus: 'SYNCED' } : p)),
    customers: prev.customers.map((c) => (syncedEntityUuids.has(c.uuid) ? { ...c, syncStatus: 'SYNCED' } : c)),
    suppliers: prev.suppliers.map((s) => (syncedEntityUuids.has(s.uuid) ? { ...s, syncStatus: 'SYNCED' } : s)),
    sales: prev.sales.map((s) => (syncedEntityUuids.has(s.uuid) ? { ...s, syncStatus: 'SYNCED' } : s)),
    payments: prev.payments.map((p) => (syncedEntityUuids.has(p.uuid) ? { ...p, syncStatus: 'SYNCED' } : p)),
    expenses: prev.expenses.map((e) => (syncedEntityUuids.has(e.uuid) ? { ...e, syncStatus: 'SYNCED' } : e)),
    stockMovements: prev.stockMovements.map((m) =>
      syncedEntityUuids.has(m.uuid) ? { ...m, syncStatus: 'SYNCED' } : m
    ),
    cashBook: prev.cashBook.map((c) => (syncedEntityUuids.has(c.uuid) ? { ...c, syncStatus: 'SYNCED' } : c)),
    tallyPersons: prev.tallyPersons.map((p) =>
      syncedEntityUuids.has(p.uuid) ? { ...p, syncStatus: 'SYNCED' } : p
    ),
    tallyEntries: prev.tallyEntries.map((e) =>
      syncedEntityUuids.has(e.uuid) ? { ...e, syncStatus: 'SYNCED' } : e
    ),
  };
}

export function useShopStore() {
  const [state, setState] = useState<ShopState>(createDefaultState);
  const [loaded, setLoaded] = useState(false);
  const [isOnline, setIsOnline] = useState<boolean>(() => navigator.onLine);
  const [firebaseUser, setFirebaseUser] = useState<User | null>(() => firebaseAuth.currentUser);
  const [syncing, setSyncing] = useState(false);
  const [syncNotice, setSyncNotice] = useState<string>('');
  const [currentAccountUuid, setCurrentAccountUuid] = useState<string | null>(null);
  const stateRef = useRef(state);
  stateRef.current = state;

  const syncInFlightRef = useRef(false);
  const resyncRequestedRef = useRef(false);
  const autoPushTimerRef = useRef<number | null>(null);

  useEffect(() => {
    return subscribeFirebaseAuth((user) => setFirebaseUser(user));
  }, []);

  useEffect(() => {
    loadShopState().then((initial) => {
      let savedUuid: string | null = null;
      try {
        savedUuid =
          window.sessionStorage.getItem(SESSION_USER_KEY) ??
          window.localStorage.getItem(REMEMBER_USER_KEY);
      } catch {
        savedUuid = null;
      }
      const matched = (initial.accounts ?? []).find(
        (a) => a.uuid === savedUuid && a.isActive
      );
      if (matched) {
        setCurrentAccountUuid(matched.uuid);
        setState({
          ...initial,
          settings: {
            ...initial.settings,
            operatorName: matched.fullName || matched.username,
          },
        });
      } else {
        setCurrentAccountUuid(null);
        setState(initial);
      }
      setLoaded(true);
    });
  }, []);

  useEffect(() => {
    if (!loaded) return;
    const timer = window.setTimeout(() => {
      void saveShopState(state);
    }, 400);
    return () => window.clearTimeout(timer);
  }, [state, loaded]);

  useEffect(() => {
    const flush = () => {
      void saveShopState(stateRef.current);
    };
    window.addEventListener('beforeunload', flush);
    window.addEventListener('pagehide', flush);
    return () => {
      window.removeEventListener('beforeunload', flush);
      window.removeEventListener('pagehide', flush);
    };
  }, []);

  useEffect(() => {
    const onOnline = () => {
      setIsOnline(true);
      // Re-promote failed items back to PENDING so offline edits push automatically when back online
      setState((prev) => {
        if (!prev.syncQueue.some((q) => q.status === 'FAILED')) return prev;
        return {
          ...prev,
          syncQueue: prev.syncQueue.map((q) =>
            q.status === 'FAILED' ? { ...q, status: 'PENDING', updatedAt: Date.now() } : q
          ),
        };
      });
    };
    const onOffline = () => setIsOnline(false);
    window.addEventListener('online', onOnline);
    window.addEventListener('offline', onOffline);
    return () => {
      window.removeEventListener('online', onOnline);
      window.removeEventListener('offline', onOffline);
    };
  }, []);

  const currentBalance = useCallback((entries: CashBookEntry[]) => {
    if (entries.length === 0) return 0;
    return entries[0].balanceAfter;
  }, []);

  const upsertProduct = useCallback(
    (input: Omit<Product, 'uuid' | 'createdAt' | 'updatedAt' | 'syncStatus'> & { uuid?: string }) => {
      setState((prev) => {
        const now = Date.now();
        const existing = input.uuid ? prev.products.find((p) => p.uuid === input.uuid) : undefined;
        const product: Product = {
          ...input,
          uuid: existing?.uuid ?? uid(),
          createdAt: existing?.createdAt ?? now,
          updatedAt: now,
          syncStatus: 'PENDING',
        };
        const products = existing
          ? prev.products.map((p) => (p.uuid === product.uuid ? product : p))
          : [product, ...prev.products];

        let stockMovements = prev.stockMovements;
        let queue = enqueueEvent(prev.syncQueue, 'PRODUCTS', product.uuid, 'UPSERT', product, prev.settings.operatorName);

        if (!existing && product.currentStock > 0) {
          const mv: StockMovement = {
            uuid: uid(),
            productUuid: product.uuid,
            productName: product.name,
            movementType: 'OPENING',
            quantityDelta: product.currentStock,
            stockBefore: 0,
            stockAfter: product.currentStock,
            unitCost: product.purchasePrice,
            referenceUuid: product.uuid,
            notes: 'Opening stock',
            userId: prev.settings.operatorName,
            createdAt: now,
            syncStatus: 'PENDING',
          };
          stockMovements = [mv, ...stockMovements];
          queue = enqueueEvent(queue, 'STOCK_HISTORY', mv.uuid, 'UPSERT', mv, prev.settings.operatorName);
        }

        return { ...prev, products, stockMovements, syncQueue: queue };
      });
    },
    []
  );

  const deleteProduct = useCallback((uuid: string) => {
    setState((prev) => ({
      ...prev,
      products: prev.products.filter((p) => p.uuid !== uuid),
      syncQueue: enqueueEvent(prev.syncQueue, 'PRODUCTS', uuid, 'DELETE', { uuid }, prev.settings.operatorName),
    }));
  }, []);

  const adjustStock = useCallback(
    (productUuid: string, movementType: StockMovement['movementType'], deltaInput: number, notes: string) => {
      setState((prev) => {
        const prod = prev.products.find((p) => p.uuid === productUuid);
        if (!prod) return prev;
        const now = Date.now();
        const absDelta = Math.abs(Math.trunc(deltaInput));
        const signedDelta =
          movementType === 'STOCK_OUT' || movementType === 'DAMAGED' || movementType === 'SALE'
            ? -absDelta
            : movementType === 'ADJUSTMENT'
              ? Math.trunc(deltaInput)
              : absDelta;
        const stockBefore = prod.currentStock;
        const stockAfter = Math.max(0, stockBefore + signedDelta);
        const updatedProduct: Product = {
          ...prod,
          currentStock: stockAfter,
          updatedAt: now,
          syncStatus: 'PENDING',
        };
        const mv: StockMovement = {
          uuid: uid(),
          productUuid: prod.uuid,
          productName: prod.name,
          movementType,
          quantityDelta: stockAfter - stockBefore,
          stockBefore,
          stockAfter,
          unitCost: prod.purchasePrice,
          referenceUuid: prod.uuid,
          notes,
          userId: prev.settings.operatorName,
          createdAt: now,
          syncStatus: 'PENDING',
        };
        let queue = enqueueEvent(prev.syncQueue, 'PRODUCTS', prod.uuid, 'UPSERT', updatedProduct, prev.settings.operatorName);
        queue = enqueueEvent(queue, 'STOCK_HISTORY', mv.uuid, 'UPSERT', mv, prev.settings.operatorName);
        return {
          ...prev,
          products: prev.products.map((p) => (p.uuid === prod.uuid ? updatedProduct : p)),
          stockMovements: [mv, ...prev.stockMovements],
          syncQueue: queue,
        };
      });
    },
    []
  );

  const completeSale = useCallback(
    (params: {
      cart: Array<{ product: Product; quantity: number; unitPrice: number }>;
      customerUuid: string;
      walkInCustomerName?: string;
      discountAmount: number;
      paidAmount: number;
      paymentMethod: string;
      customPaymentMethod: string;
      notes: string;
    }): Sale | null => {
      if (params.cart.length === 0) return null;

      const snapshot = stateRef.current;
      const now = Date.now();
      const saleUuid = uid();
      const datePrefix = `INV-${new Date(now).toISOString().slice(2, 10).replace(/-/g, '')}-`;
      const existingInvoices = new Set(snapshot.sales.map((s) => s.invoiceNumber));
      let seq = snapshot.sales.length + 1;
      let invoiceNumber = `${datePrefix}${String(seq).padStart(4, '0')}`;
      while (existingInvoices.has(invoiceNumber)) {
        seq += 1;
        invoiceNumber = `${datePrefix}${String(seq).padStart(4, '0')}`;
      }

      const savedCustomerSnap = params.customerUuid
        ? snapshot.customers.find((c) => c.uuid === params.customerUuid && !c.isDefault)
        : undefined;
      const defaultWalkInSnap = snapshot.customers.find((c) => c.isDefault);
      const invoiceLang = snapshot.settings.invoiceLanguage ?? snapshot.settings.language ?? 'bn';
      const fallbackWalkInName = invoiceLang === 'bn' ? 'সাধারণ ক্রেতা' : 'Walk-in Customer';
      const resolvedCustomerName = savedCustomerSnap
        ? savedCustomerSnap.name
        : params.walkInCustomerName?.trim() || fallbackWalkInName;
      const resolvedCustomerPhone = savedCustomerSnap?.phone ?? '';

      const items: SaleItem[] = params.cart.map((line) => {
        const lineTotal = line.unitPrice * line.quantity;
        const lineCost = line.product.purchasePrice * line.quantity;
        return {
          uuid: uid(),
          saleUuid,
          productUuid: line.product.uuid,
          productName: line.product.name,
          sku: line.product.sku,
          quantity: line.quantity,
          unitPrice: line.unitPrice,
          purchasePrice: line.product.purchasePrice,
          discount: 0,
          lineTotal,
          lineProfit: lineTotal - lineCost,
          warrantyPeriod: line.product.warrantyPeriod,
          serialOrImei: line.product.serialOrImei,
        };
      });

      const subtotal = items.reduce((sum, i) => sum + i.lineTotal, 0);
      const discount = Math.max(0, Math.min(subtotal, params.discountAmount));
      const grandTotal = Math.max(0, subtotal - discount);
      const paid = Math.max(0, Math.min(grandTotal, params.paidAmount));
      const due = Math.max(0, grandTotal - paid);
      const totalPurchaseCost = items.reduce((sum, i) => sum + i.purchasePrice * i.quantity, 0);
      const grossProfit = grandTotal - totalPurchaseCost;

      const customerToLinkUuid = (savedCustomerSnap ?? (due > 0 ? defaultWalkInSnap : undefined))?.uuid ?? '';

      const sale: Sale = {
        uuid: saleUuid,
        invoiceNumber,
        customerUuid: customerToLinkUuid,
        customerName: resolvedCustomerName,
        customerPhone: resolvedCustomerPhone,
        subtotal,
        discountAmount: discount,
        grandTotal,
        paidAmount: paid,
        dueAmount: due,
        totalPurchaseCost,
        grossProfit,
        paymentMethod: params.paymentMethod,
        customPaymentMethod: params.customPaymentMethod,
        notes: params.notes,
        userId: snapshot.settings.operatorName,
        userName: snapshot.settings.operatorName,
        saleDate: now,
        createdAt: now,
        updatedAt: now,
        items,
        syncStatus: 'PENDING',
      };

      setState((prev) => {
        let queue = prev.syncQueue;
        const newMovements: StockMovement[] = [];
        const cartByProductUuid = new Map(params.cart.map((l) => [l.product.uuid, l]));
        const updatedProducts = prev.products.map((prod) => {
          const cartLine = cartByProductUuid.get(prod.uuid);
          if (!cartLine) return prod;
          const stockAfter = Math.max(0, prod.currentStock - cartLine.quantity);
          const updated: Product = {
            ...prod,
            currentStock: stockAfter,
            updatedAt: now,
            syncStatus: 'PENDING',
          };
          const mv: StockMovement = {
            uuid: uid(),
            productUuid: prod.uuid,
            productName: prod.name,
            movementType: 'SALE',
            quantityDelta: -cartLine.quantity,
            stockBefore: prod.currentStock,
            stockAfter,
            unitCost: prod.purchasePrice,
            referenceUuid: saleUuid,
            notes: invoiceNumber,
            userId: prev.settings.operatorName,
            createdAt: now,
            syncStatus: 'PENDING',
          };
          newMovements.push(mv);
          queue = enqueueEvent(queue, 'PRODUCTS', updated.uuid, 'UPSERT', updated, prev.settings.operatorName);
          queue = enqueueEvent(queue, 'STOCK_HISTORY', mv.uuid, 'UPSERT', mv, prev.settings.operatorName);
          return updated;
        });

        let updatedCustomers = prev.customers;
        const customerToLink = customerToLinkUuid
          ? prev.customers.find((c) => c.uuid === customerToLinkUuid)
          : undefined;
        if (customerToLink) {
          const updatedCustomer: Customer = {
            ...customerToLink,
            totalPurchase: customerToLink.totalPurchase + grandTotal,
            totalPaid: customerToLink.totalPaid + paid,
            totalDue: customerToLink.totalDue + due,
            updatedAt: now,
            syncStatus: 'PENDING',
          };
          updatedCustomers = prev.customers.map((c) => (c.uuid === customerToLink.uuid ? updatedCustomer : c));
          queue = enqueueEvent(queue, 'CUSTOMERS', updatedCustomer.uuid, 'UPSERT', updatedCustomer, prev.settings.operatorName);
        }

        let payments = prev.payments;
        let cashBook = prev.cashBook;
        if (paid > 0) {
          const payment: Payment = {
            uuid: uid(),
            referenceType: 'SALE',
            referenceUuid: saleUuid,
            partyType: 'CUSTOMER',
            partyUuid: customerToLink?.uuid ?? '',
            partyName: resolvedCustomerName,
            amount: paid,
            paymentMethod: params.paymentMethod,
            customPaymentMethod: params.customPaymentMethod,
            direction: 'IN',
            notes: invoiceNumber,
            userId: prev.settings.operatorName,
            paymentDate: now,
            createdAt: now,
            syncStatus: 'PENDING',
          };
          payments = [payment, ...payments];
          queue = enqueueEvent(queue, 'PAYMENTS', payment.uuid, 'UPSERT', payment, prev.settings.operatorName);

          const prevBal = currentBalance(cashBook);
          const cashEntry: CashBookEntry = {
            uuid: uid(),
            entryType: 'CASH_IN',
            sourceType: 'SALE',
            referenceUuid: saleUuid,
            description: `${invoiceNumber} (${resolvedCustomerName})`,
            amount: paid,
            balanceAfter: prevBal + paid,
            entryDate: now,
            userId: prev.settings.operatorName,
            createdAt: now,
            syncStatus: 'PENDING',
          };
          cashBook = [cashEntry, ...cashBook];
          queue = enqueueEvent(queue, 'CASH_BOOK', cashEntry.uuid, 'UPSERT', cashEntry, prev.settings.operatorName);
        }

        const { items: _omittedItems, ...saleHeader } = sale;
        void _omittedItems;
        queue = enqueueEvent(queue, 'SALES', sale.uuid, 'UPSERT', saleHeader, prev.settings.operatorName);
        for (const item of items) {
          queue = enqueueEvent(queue, 'SALE_ITEMS', item.uuid, 'UPSERT', item, prev.settings.operatorName);
        }

        return {
          ...prev,
          products: updatedProducts,
          customers: updatedCustomers,
          sales: [sale, ...prev.sales],
          payments,
          stockMovements: [...newMovements, ...prev.stockMovements],
          cashBook,
          syncQueue: queue,
        };
      });

      return sale;
    },
    [currentBalance]
  );

  const addCustomer = useCallback((input: { name: string; phone: string; address: string }) => {
    setState((prev) => {
      const now = Date.now();
      const customer: Customer = {
        uuid: uid(),
        name: input.name.trim(),
        phone: input.phone.trim(),
        address: input.address.trim(),
        totalPurchase: 0,
        totalPaid: 0,
        totalDue: 0,
        isDefault: false,
        isActive: true,
        createdAt: now,
        updatedAt: now,
        syncStatus: 'PENDING',
      };
      return {
        ...prev,
        customers: [...prev.customers, customer],
        syncQueue: enqueueEvent(prev.syncQueue, 'CUSTOMERS', customer.uuid, 'UPSERT', customer, prev.settings.operatorName),
      };
    });
  }, []);

  const collectCustomerDue = useCallback(
    (customerUuid: string, amount: number, paymentMethod: string, notes: string) => {
      if (amount <= 0) return;
      setState((prev) => {
        const cust = prev.customers.find((c) => c.uuid === customerUuid);
        if (!cust) return prev;
        const now = Date.now();
        const collected = Math.min(amount, cust.totalDue > 0 ? cust.totalDue : amount);
        const updatedCust: Customer = {
          ...cust,
          totalPaid: cust.totalPaid + collected,
          totalDue: Math.max(0, cust.totalDue - collected),
          updatedAt: now,
          syncStatus: 'PENDING',
        };
        const payment: Payment = {
          uuid: uid(),
          referenceType: 'DUE_COLLECTION',
          referenceUuid: cust.uuid,
          partyType: 'CUSTOMER',
          partyUuid: cust.uuid,
          partyName: cust.name,
          amount: collected,
          paymentMethod,
          customPaymentMethod: '',
          direction: 'IN',
          notes: notes || 'Due Collection',
          userId: prev.settings.operatorName,
          paymentDate: now,
          createdAt: now,
          syncStatus: 'PENDING',
        };
        const cashEntry: CashBookEntry = {
          uuid: uid(),
          entryType: 'CASH_IN',
          sourceType: 'DUE_COLLECTION',
          referenceUuid: payment.uuid,
          description: `Due collected: ${cust.name}`,
          amount: collected,
          balanceAfter: currentBalance(prev.cashBook) + collected,
          entryDate: now,
          userId: prev.settings.operatorName,
          createdAt: now,
          syncStatus: 'PENDING',
        };
        let queue = enqueueEvent(prev.syncQueue, 'CUSTOMERS', updatedCust.uuid, 'UPSERT', updatedCust, prev.settings.operatorName);
        queue = enqueueEvent(queue, 'PAYMENTS', payment.uuid, 'UPSERT', payment, prev.settings.operatorName);
        queue = enqueueEvent(queue, 'CASH_BOOK', cashEntry.uuid, 'UPSERT', cashEntry, prev.settings.operatorName);
        return {
          ...prev,
          customers: prev.customers.map((c) => (c.uuid === cust.uuid ? updatedCust : c)),
          payments: [payment, ...prev.payments],
          cashBook: [cashEntry, ...prev.cashBook],
          syncQueue: queue,
        };
      });
    },
    [currentBalance]
  );

  const addSupplier = useCallback(
    (input: { name: string; phone: string; address: string; companyName: string; totalDue?: number }) => {
      setState((prev) => {
        const now = Date.now();
        const supplier: Supplier = {
          uuid: uid(),
          name: input.name.trim(),
          phone: input.phone.trim(),
          address: input.address.trim(),
          companyName: input.companyName.trim(),
          totalPurchased: input.totalDue ?? 0,
          totalPaid: 0,
          totalDue: input.totalDue ?? 0,
          createdAt: now,
          updatedAt: now,
          syncStatus: 'PENDING',
        };
        return {
          ...prev,
          suppliers: [supplier, ...prev.suppliers],
          syncQueue: enqueueEvent(prev.syncQueue, 'SUPPLIERS', supplier.uuid, 'UPSERT', supplier, prev.settings.operatorName),
        };
      });
    },
    []
  );

  const paySupplier = useCallback(
    (supplierUuid: string, amount: number, paymentMethod: string, notes: string) => {
      if (amount <= 0) return;
      setState((prev) => {
        const sup = prev.suppliers.find((s) => s.uuid === supplierUuid);
        if (!sup) return prev;
        const now = Date.now();
        const updatedSup: Supplier = {
          ...sup,
          totalPaid: sup.totalPaid + amount,
          totalDue: Math.max(0, sup.totalDue - amount),
          updatedAt: now,
          syncStatus: 'PENDING',
        };
        const payment: Payment = {
          uuid: uid(),
          referenceType: 'SUPPLIER_PAYMENT',
          referenceUuid: sup.uuid,
          partyType: 'SUPPLIER',
          partyUuid: sup.uuid,
          partyName: sup.name,
          amount,
          paymentMethod,
          customPaymentMethod: '',
          direction: 'OUT',
          notes: notes || 'Supplier Payment',
          userId: prev.settings.operatorName,
          paymentDate: now,
          createdAt: now,
          syncStatus: 'PENDING',
        };
        const cashEntry: CashBookEntry = {
          uuid: uid(),
          entryType: 'CASH_OUT',
          sourceType: 'SUPPLIER_PAYMENT',
          referenceUuid: payment.uuid,
          description: `Paid supplier: ${sup.name}`,
          amount,
          balanceAfter: currentBalance(prev.cashBook) - amount,
          entryDate: now,
          userId: prev.settings.operatorName,
          createdAt: now,
          syncStatus: 'PENDING',
        };
        let queue = enqueueEvent(prev.syncQueue, 'SUPPLIERS', updatedSup.uuid, 'UPSERT', updatedSup, prev.settings.operatorName);
        queue = enqueueEvent(queue, 'PAYMENTS', payment.uuid, 'UPSERT', payment, prev.settings.operatorName);
        queue = enqueueEvent(queue, 'CASH_BOOK', cashEntry.uuid, 'UPSERT', cashEntry, prev.settings.operatorName);
        return {
          ...prev,
          suppliers: prev.suppliers.map((s) => (s.uuid === sup.uuid ? updatedSup : s)),
          payments: [payment, ...prev.payments],
          cashBook: [cashEntry, ...prev.cashBook],
          syncQueue: queue,
        };
      });
    },
    [currentBalance]
  );

  const addCashBookManual = useCallback(
    (entryType: 'OPENING' | 'CASH_IN' | 'CASH_OUT', amount: number, description: string) => {
      if (amount <= 0) return;
      setState((prev) => {
        const now = Date.now();
        const prevBal = currentBalance(prev.cashBook);
        const nextBal = entryType === 'CASH_OUT' ? prevBal - amount : prevBal + amount;
        const entry: CashBookEntry = {
          uuid: uid(),
          entryType,
          sourceType: 'MANUAL',
          referenceUuid: '',
          description,
          amount,
          balanceAfter: nextBal,
          entryDate: now,
          userId: prev.settings.operatorName,
          createdAt: now,
          syncStatus: 'PENDING',
        };
        return {
          ...prev,
          cashBook: [entry, ...prev.cashBook],
          syncQueue: enqueueEvent(prev.syncQueue, 'CASH_BOOK', entry.uuid, 'UPSERT', entry, prev.settings.operatorName),
        };
      });
    },
    [currentBalance]
  );

  const addExpense = useCallback(
    (input: { title: string; category: string; amount: number; paymentMethod: string; description: string }) => {
      if (input.amount <= 0) return;
      setState((prev) => {
        const now = Date.now();
        const expense: Expense = {
          uuid: uid(),
          title: input.title.trim(),
          category: input.category,
          amount: input.amount,
          expenseDate: now,
          paymentMethod: input.paymentMethod,
          customPaymentMethod: '',
          description: input.description.trim(),
          userId: prev.settings.operatorName,
          createdAt: now,
          updatedAt: now,
          syncStatus: 'PENDING',
        };
        const cashEntry: CashBookEntry = {
          uuid: uid(),
          entryType: 'CASH_OUT',
          sourceType: 'EXPENSE',
          referenceUuid: expense.uuid,
          description: `${expense.title} (${expense.category})`,
          amount: expense.amount,
          balanceAfter: currentBalance(prev.cashBook) - expense.amount,
          entryDate: now,
          userId: prev.settings.operatorName,
          createdAt: now,
          syncStatus: 'PENDING',
        };
        let queue = enqueueEvent(prev.syncQueue, 'EXPENSES', expense.uuid, 'UPSERT', expense, prev.settings.operatorName);
        queue = enqueueEvent(queue, 'CASH_BOOK', cashEntry.uuid, 'UPSERT', cashEntry, prev.settings.operatorName);
        return {
          ...prev,
          expenses: [expense, ...prev.expenses],
          cashBook: [cashEntry, ...prev.cashBook],
          syncQueue: queue,
        };
      });
    },
    [currentBalance]
  );

  const deleteExpense = useCallback((uuid: string) => {
    setState((prev) => ({
      ...prev,
      expenses: prev.expenses.filter((e) => e.uuid !== uuid),
      syncQueue: enqueueEvent(prev.syncQueue, 'EXPENSES', uuid, 'DELETE', { uuid }, prev.settings.operatorName),
    }));
  }, []);

  const upsertTallyPerson = useCallback(
    (input: {
      uuid?: string;
      name: string;
      phone: string;
      address?: string;
      photoData?: string;
      notes: string;
    }): TallyPerson | null => {
      const cleanName = input.name.trim();
      if (!cleanName) return null;
      const now = Date.now();
      const existingSnap = input.uuid
        ? stateRef.current.tallyPersons.find((p) => p.uuid === input.uuid)
        : undefined;
      const person: TallyPerson = {
        uuid: existingSnap?.uuid ?? uid(),
        name: cleanName,
        phone: input.phone.trim(),
        address: (input.address ?? '').trim(),
        photoData: (input.photoData ?? '').trim(),
        notes: input.notes.trim(),
        totalGiven: existingSnap?.totalGiven ?? 0,
        totalReceived: existingSnap?.totalReceived ?? 0,
        netBalance: existingSnap?.netBalance ?? 0,
        lastEntryAt: existingSnap?.lastEntryAt ?? now,
        createdAt: existingSnap?.createdAt ?? now,
        updatedAt: now,
        syncStatus: 'PENDING',
      };
      setState((prev) => {
        const existing = prev.tallyPersons.find((p) => p.uuid === person.uuid);
        const mergedPerson: TallyPerson = existing
          ? {
              ...existing,
              name: person.name,
              phone: person.phone,
              address: person.address,
              photoData: person.photoData,
              notes: person.notes,
              updatedAt: now,
              syncStatus: 'PENDING',
            }
          : person;
        const nextPersons = existing
          ? prev.tallyPersons.map((p) => (p.uuid === mergedPerson.uuid ? mergedPerson : p))
          : [mergedPerson, ...prev.tallyPersons];
        const nextEntries = existing
          ? prev.tallyEntries.map((e) => (e.personUuid === mergedPerson.uuid ? { ...e, personName: cleanName } : e))
          : prev.tallyEntries;
        return {
          ...prev,
          tallyPersons: nextPersons,
          tallyEntries: nextEntries,
          syncQueue: enqueueEvent(
            prev.syncQueue,
            'TALLY_PERSONS',
            mergedPerson.uuid,
            'UPSERT',
            mergedPerson,
            prev.settings.operatorName
          ),
        };
      });
      return person;
    },
    []
  );

  const deleteTallyPerson = useCallback((personUuid: string) => {
    setState((prev) => {
      const removedEntries = prev.tallyEntries.filter((e) => e.personUuid === personUuid);
      let queue = prev.syncQueue;
      for (const entry of removedEntries) {
        queue = enqueueEvent(
          queue,
          'TALLY_ENTRIES',
          entry.uuid,
          'DELETE',
          { uuid: entry.uuid },
          prev.settings.operatorName
        );
      }
      queue = enqueueEvent(
        queue,
        'TALLY_PERSONS',
        personUuid,
        'DELETE',
        { uuid: personUuid },
        prev.settings.operatorName
      );
      return {
        ...prev,
        tallyPersons: prev.tallyPersons.filter((p) => p.uuid !== personUuid),
        tallyEntries: prev.tallyEntries.filter((e) => e.personUuid !== personUuid),
        syncQueue: queue,
      };
    });
  }, []);

  const addTallyEntry = useCallback(
    (input: {
      personUuid: string;
      entryType: 'GIVEN' | 'RECEIVED';
      amount: number;
      purpose: string;
      notes: string;
      entryDate?: number;
    }): TallyEntry | null => {
      if (!(input.amount > 0)) return null;
      const snapshot = stateRef.current;
      const personSnap = snapshot.tallyPersons.find((p) => p.uuid === input.personUuid);
      if (!personSnap) return null;

      const now = Date.now();
      const stamp = input.entryDate ?? now;
      const entry: TallyEntry = {
        uuid: uid(),
        personUuid: personSnap.uuid,
        personName: personSnap.name,
        entryType: input.entryType,
        amount: input.amount,
        purpose: input.purpose.trim(),
        notes: input.notes.trim(),
        entryDate: stamp,
        userId: snapshot.settings.operatorName,
        createdAt: now,
        updatedAt: now,
        syncStatus: 'PENDING',
      };

      setState((prev) => {
        const person = prev.tallyPersons.find((p) => p.uuid === input.personUuid);
        if (!person) return prev;

        const nextEntries = [entry, ...prev.tallyEntries];
        const personEntries = nextEntries.filter((e) => e.personUuid === person.uuid);
        const totalGiven = personEntries
          .filter((e) => e.entryType === 'GIVEN')
          .reduce((sum, e) => sum + e.amount, 0);
        const totalReceived = personEntries
          .filter((e) => e.entryType === 'RECEIVED')
          .reduce((sum, e) => sum + e.amount, 0);
        const maxDate = personEntries.reduce((m, e) => Math.max(m, e.entryDate), stamp);

        const updatedPerson: TallyPerson = {
          ...person,
          totalGiven,
          totalReceived,
          netBalance: totalGiven - totalReceived,
          lastEntryAt: maxDate,
          updatedAt: now,
          syncStatus: 'PENDING',
        };

        let queue = enqueueEvent(
          prev.syncQueue,
          'TALLY_ENTRIES',
          entry.uuid,
          'UPSERT',
          entry,
          prev.settings.operatorName
        );
        queue = enqueueEvent(
          queue,
          'TALLY_PERSONS',
          updatedPerson.uuid,
          'UPSERT',
          updatedPerson,
          prev.settings.operatorName
        );

        return {
          ...prev,
          tallyPersons: prev.tallyPersons
            .map((p) => (p.uuid === updatedPerson.uuid ? updatedPerson : p))
            .sort((a, b) => b.lastEntryAt - a.lastEntryAt),
          tallyEntries: nextEntries,
          syncQueue: queue,
        };
      });
      return entry;
    },
    []
  );

  const deleteTallyEntry = useCallback((entryUuid: string) => {
    setState((prev) => {
      const target = prev.tallyEntries.find((e) => e.uuid === entryUuid);
      if (!target) return prev;
      const now = Date.now();
      const nextEntries = prev.tallyEntries.filter((e) => e.uuid !== entryUuid);
      const person = prev.tallyPersons.find((p) => p.uuid === target.personUuid);
      let queue = enqueueEvent(
        prev.syncQueue,
        'TALLY_ENTRIES',
        entryUuid,
        'DELETE',
        { uuid: entryUuid },
        prev.settings.operatorName
      );
      let nextPersons = prev.tallyPersons;
      if (person) {
        const remaining = nextEntries.filter((e) => e.personUuid === person.uuid);
        const totalGiven = remaining
          .filter((e) => e.entryType === 'GIVEN')
          .reduce((sum, e) => sum + e.amount, 0);
        const totalReceived = remaining
          .filter((e) => e.entryType === 'RECEIVED')
          .reduce((sum, e) => sum + e.amount, 0);
        const maxDate = remaining.reduce((m, e) => Math.max(m, e.entryDate), person.createdAt);
        const updatedPerson: TallyPerson = {
          ...person,
          totalGiven,
          totalReceived,
          netBalance: totalGiven - totalReceived,
          lastEntryAt: maxDate,
          updatedAt: now,
          syncStatus: 'PENDING',
        };
        nextPersons = prev.tallyPersons.map((p) => (p.uuid === person.uuid ? updatedPerson : p));
        queue = enqueueEvent(
          queue,
          'TALLY_PERSONS',
          updatedPerson.uuid,
          'UPSERT',
          updatedPerson,
          prev.settings.operatorName
        );
      }
      return {
        ...prev,
        tallyPersons: nextPersons,
        tallyEntries: nextEntries,
        syncQueue: queue,
      };
    });
  }, []);

  const updateSettings = useCallback((patch: Partial<ShopSettings>) => {
    setState((prev) => ({
      ...prev,
      settings: { ...prev.settings, ...patch },
    }));
  }, []);

  const buildSettingsSyncPayload = (s: ShopSettings, updatedAt: number) => ({
    uuid: 'shop_profile_settings',
    shopName: s.shopName,
    ownerName: s.operatorName,
    shopAddress: s.shopAddress,
    shopPhone: s.shopPhone,
    shopEmail: '',
    shopLogoData: s.shopLogoData,
    facebookPageUrl: s.facebookPageUrl,
    invoiceFooter: '',
    invoiceLanguage: s.invoiceLanguage,
    updatedAt,
  });

  const saveShopProfile = useCallback(
    (patch: {
      shopName?: string;
      shopPhone?: string;
      shopAddress?: string;
      shopLogoData?: string;
      facebookPageUrl?: string;
      invoiceLanguage?: LanguageCode;
    }) => {
      setState((prev) => {
        const now = Date.now();
        const nextSettings: ShopSettings = {
          ...prev.settings,
          shopName: patch.shopName !== undefined ? patch.shopName.trim() || 'MR Shop' : prev.settings.shopName,
          shopPhone: patch.shopPhone !== undefined ? patch.shopPhone.trim() : prev.settings.shopPhone,
          shopAddress: patch.shopAddress !== undefined ? patch.shopAddress.trim() : prev.settings.shopAddress,
          shopLogoData: patch.shopLogoData !== undefined ? patch.shopLogoData : prev.settings.shopLogoData,
          facebookPageUrl:
            patch.facebookPageUrl !== undefined ? patch.facebookPageUrl.trim() : prev.settings.facebookPageUrl,
          invoiceLanguage: patch.invoiceLanguage ?? prev.settings.invoiceLanguage,
          settingsUpdatedAt: now,
        };
        const queue = enqueueEvent(
          prev.syncQueue,
          'SETTINGS',
          'shop_profile_settings',
          'UPSERT',
          buildSettingsSyncPayload(nextSettings, now),
          prev.settings.operatorName
        );
        return {
          ...prev,
          settings: nextSettings,
          syncQueue: queue,
        };
      });
    },
    []
  );

  const setInvoiceLanguage = useCallback(
    (invoiceLanguage: LanguageCode) => {
      saveShopProfile({ invoiceLanguage });
    },
    [saveShopProfile]
  );

  const updateInventoryThresholdSettings = useCallback(
    (params: {
      defaultThreshold: number;
      useGlobalThreshold: boolean;
      notifyLowStock: boolean;
      applyToAllProducts: boolean;
    }) => {
      const safeThreshold = Math.max(1, Math.min(9999, Math.trunc(params.defaultThreshold || 5)));
      setState((prev) => {
        const now = Date.now();
        let products = prev.products;
        let queue = prev.syncQueue;

        if (params.applyToAllProducts) {
          products = prev.products.map((p) => {
            if (p.status !== 'ACTIVE' || p.minStockAlert === safeThreshold) return p;
            const updated: Product = {
              ...p,
              minStockAlert: safeThreshold,
              updatedAt: now,
              syncStatus: 'PENDING',
            };
            queue = enqueueEvent(queue, 'PRODUCTS', updated.uuid, 'UPSERT', updated, prev.settings.operatorName);
            return updated;
          });
        }

        return {
          ...prev,
          products,
          syncQueue: queue,
          settings: {
            ...prev.settings,
            defaultMinStockThreshold: safeThreshold,
            useGlobalMinStockThreshold: params.useGlobalThreshold,
            notifyLowStock: params.notifyLowStock,
            dismissedLowStockSignature: '',
          },
        };
      });
    },
    []
  );

  const restoreState = useCallback((incoming: Partial<ShopState>) => {
    setState((prev) => ({
      ...prev,
      products: incoming.products ?? prev.products,
      customers:
        incoming.customers && incoming.customers.length > 0 ? incoming.customers : prev.customers,
      suppliers: incoming.suppliers ?? prev.suppliers,
      sales: incoming.sales ?? prev.sales,
      payments: incoming.payments ?? prev.payments,
      expenses: incoming.expenses ?? prev.expenses,
      stockMovements: incoming.stockMovements ?? prev.stockMovements,
      cashBook: incoming.cashBook ?? prev.cashBook,
      tallyPersons: incoming.tallyPersons ?? prev.tallyPersons,
      tallyEntries: incoming.tallyEntries ?? prev.tallyEntries,
      accounts: prev.accounts,
      settings: incoming.settings
        ? {
            ...prev.settings,
            shopName: incoming.settings.shopName || prev.settings.shopName,
            shopPhone: incoming.settings.shopPhone ?? prev.settings.shopPhone,
            shopAddress: incoming.settings.shopAddress ?? prev.settings.shopAddress,
            shopLogoData: incoming.settings.shopLogoData ?? prev.settings.shopLogoData,
            facebookPageUrl: incoming.settings.facebookPageUrl ?? prev.settings.facebookPageUrl,
            invoiceLanguage: incoming.settings.invoiceLanguage ?? prev.settings.invoiceLanguage,
            settingsUpdatedAt: Math.max(
              prev.settings.settingsUpdatedAt,
              incoming.settings.settingsUpdatedAt ?? 0
            ),
          }
        : prev.settings,
    }));
  }, []);

  const persistLoginSession = useCallback((account: ShopAccount, rememberMe: boolean) => {
    try {
      window.sessionStorage.setItem(SESSION_USER_KEY, account.uuid);
      if (rememberMe) {
        window.localStorage.setItem(REMEMBER_USER_KEY, account.uuid);
      } else {
        window.localStorage.removeItem(REMEMBER_USER_KEY);
      }
    } catch {
      // ignore storage failure
    }
    setCurrentAccountUuid(account.uuid);
    setState((prev) => ({
      ...prev,
      settings: {
        ...prev.settings,
        operatorName: account.fullName || account.username,
      },
    }));
  }, []);

  const loginWithPassword = useCallback(
    async (username: string, password: string, rememberMe: boolean) => {
      const accounts = stateRef.current.accounts ?? [];
      const res = await authenticateByPassword(accounts, username, password);
      if (!res.ok) return { ok: false, error: res.error };
      persistLoginSession(res.account, rememberMe);
      return { ok: true };
    },
    [persistLoginSession]
  );

  const loginWithPin = useCallback(
    async (username: string, pin: string, rememberMe: boolean) => {
      const accounts = stateRef.current.accounts ?? [];
      const res = await authenticateByPin(accounts, username, pin);
      if (!res.ok) return { ok: false, error: res.error };
      persistLoginSession(res.account, rememberMe);
      return { ok: true };
    },
    [persistLoginSession]
  );

  const loginWithGoogle = useCallback(
    async (rememberMe: boolean): Promise<{ ok: boolean; error?: string }> => {
      if (!navigator.onLine) {
        return { ok: false, error: 'OFFLINE' };
      }
      try {
        const fbUser = await signInWithGoogleWeb();
        const accounts = stateRef.current.accounts ?? [];
        const resolved = resolveGoogleLoginAccount(accounts, {
          uid: fbUser.uid,
          email: fbUser.email,
          displayName: fbUser.displayName,
        });
        if (!resolved.ok) {
          return { ok: false, error: resolved.error };
        }
        if (resolved.accounts !== accounts) {
          setState((prev) => ({ ...prev, accounts: resolved.accounts }));
        }
        persistLoginSession(resolved.account, rememberMe);
        return { ok: true };
      } catch (err) {
        const code =
          typeof err === 'object' && err !== null && 'code' in err
            ? String((err as { code?: unknown }).code ?? '')
            : '';
        const msg = err instanceof Error ? err.message : String(err ?? '');
        if (
          code === 'auth/popup-closed-by-user' ||
          code === 'auth/cancelled-popup-request' ||
          /cancel/i.test(msg)
        ) {
          return { ok: false, error: 'CANCELLED' };
        }
        return { ok: false, error: msg || 'GOOGLE_FAILED' };
      }
    },
    [persistLoginSession]
  );

  const logoutAccount = useCallback(() => {
    try {
      window.sessionStorage.removeItem(SESSION_USER_KEY);
      window.localStorage.removeItem(REMEMBER_USER_KEY);
    } catch {
      // ignore
    }
    setCurrentAccountUuid(null);
  }, []);

  const changeOwnPassword = useCallback(
    async (currentPassword: string, newPassword: string, optionalNewPin?: string) => {
      if (!currentAccountUuid) return { ok: false, error: 'NOT_FOUND' };
      const accounts = stateRef.current.accounts ?? [];
      const res = await updateAccountPassword(
        accounts,
        currentAccountUuid,
        currentPassword,
        newPassword,
        optionalNewPin
      );
      if (!res.ok) return { ok: false, error: res.error };
      setState((prev) => ({ ...prev, accounts: res.accounts }));
      return { ok: true };
    },
    [currentAccountUuid]
  );

  const saveStaffAccount = useCallback(
    async (input: {
      uuid?: string;
      username: string;
      fullName: string;
      role: AccountRole;
      password?: string;
      pin?: string;
      isActive: boolean;
    }) => {
      const actor = currentAccountUuid ?? '';
      const accounts = stateRef.current.accounts ?? [];
      const res = await upsertStaffAccountList(accounts, actor, input, uid);
      if (!res.ok) return { ok: false, error: res.error };
      setState((prev) => ({
        ...prev,
        accounts: res.accounts,
        settings:
          res.updated && res.updated.uuid === actor
            ? { ...prev.settings, operatorName: res.updated.fullName || res.updated.username }
            : prev.settings,
      }));
      return { ok: true };
    },
    [currentAccountUuid]
  );

  const deleteStaffAccount = useCallback(
    (targetUuid: string) => {
      const actor = currentAccountUuid ?? '';
      const accounts = stateRef.current.accounts ?? [];
      const res = removeStaffAccountFromList(accounts, actor, targetUuid);
      if (!res.ok) return { ok: false, error: res.error };
      setState((prev) => ({ ...prev, accounts: res.accounts }));
      return { ok: true };
    },
    [currentAccountUuid]
  );

  const executeDeltaPush = useCallback(async (includePull: boolean) => {
    if (!navigator.onLine) {
      if (includePull) {
        setSyncNotice('Offline — changes saved locally');
      }
      return;
    }

    const initialSnapshot = stateRef.current;
    const initialPending = initialSnapshot.syncQueue.filter(
      (q) => q.status === 'PENDING' || (includePull && q.status === 'FAILED')
    );
    const fbSignedIn = Boolean(firebaseAuth.currentUser);
    const hasSheets = Boolean(initialSnapshot.settings.appsScriptUrl);
    const preDecision = decideAutoSync({
      loaded: true,
      isOnline: navigator.onLine,
      hasFirebaseUser: fbSignedIn,
      hasSheetsUrl: hasSheets,
      pendingCount: initialPending.length,
      forceManualSync: includePull,
      lastCloudSyncAt: initialSnapshot.settings.lastCloudSyncAt,
    });
    if (!preDecision.shouldRun) {
      return;
    }

    if (syncInFlightRef.current) {
      resyncRequestedRef.current = true;
      return;
    }

    syncInFlightRef.current = true;
    setSyncing(true);
    try {
      const snapshot = stateRef.current;
      const pending = snapshot.syncQueue.filter(
        (q) => q.status === 'PENDING' || (includePull && q.status === 'FAILED')
      );
      const notices: string[] = [];

      if (pending.length > 0 && (fbSignedIn || hasSheets)) {
        const batch = pending.slice(0, 50);
        const batchUuids = new Set(batch.map((b) => b.eventUuid));

        let fbAccepted = new Set<string>(batch.map((b) => b.eventUuid));
        let fbOk = !fbSignedIn;
        let fbError = '';
        if (fbSignedIn) {
          const fbRes = await pushSyncQueueToFirestore(batch);
          fbOk = !fbRes.error && fbRes.acceptedUuids.length === batch.length;
          fbAccepted = new Set(fbRes.acceptedUuids);
          if (fbRes.error) fbError = fbRes.error;
          if (fbRes.acceptedUuids.length > 0) {
            notices.push(`↑${fbRes.acceptedUuids.length} Firebase`);
          }
        }

        let gsAccepted = new Set<string>(batch.map((b) => b.eventUuid));
        let gsOk = !hasSheets;
        let gsError = '';
        if (hasSheets) {
          const gsRes = await syncBatchToAppsScript(
            snapshot.settings.appsScriptUrl,
            snapshot.settings.spreadsheetId,
            batch
          );
          gsOk = gsRes.success;
          gsAccepted = new Set(gsRes.acceptedUuids.length > 0 ? gsRes.acceptedUuids : batch.map((b) => b.eventUuid));
          if (!gsRes.success) gsError = gsRes.error ?? 'Sheets sync error';
          if (gsRes.success && gsAccepted.size > 0) {
            notices.push(`↑${gsAccepted.size} Sheets`);
          }
        }

        const primaryOk = fbSignedIn ? fbOk : gsOk;
        const acceptedAll = new Set(
          fbSignedIn
            ? batch.map((b) => b.eventUuid).filter((id) => fbAccepted.has(id))
            : batch.map((b) => b.eventUuid).filter((id) => gsAccepted.has(id))
        );
        const acceptedEntityUuids = new Set(
          batch.filter((b) => acceptedAll.has(b.eventUuid)).map((b) => b.entityUuid)
        );
        const errMsg = [fbError, gsError].filter(Boolean).join(' • ');

        setState((prev) => {
          const updatedQueue = prev.syncQueue
            .filter((q) => !acceptedAll.has(q.eventUuid))
            .map((q) =>
              batchUuids.has(q.eventUuid) && !primaryOk
                ? {
                    ...q,
                    status: 'FAILED' as const,
                    retryCount: q.retryCount + 1,
                    lastError: errMsg || 'Sync failed',
                    updatedAt: Date.now(),
                  }
                : q
            );
          const syncedState = markEntitiesSynced(prev, acceptedEntityUuids);
          return {
            ...syncedState,
            syncQueue: updatedQueue,
            settings: {
              ...prev.settings,
              lastCloudSyncAt: acceptedAll.size > 0 ? Date.now() : prev.settings.lastCloudSyncAt,
            },
          };
        });

        if (errMsg) notices.push(errMsg);
      }

      if (preDecision.shouldPull && firebaseAuth.currentUser) {
        const sinceMs = stateRef.current.settings.lastCloudSyncAt;
        const { uid: fbUid, docs } = await fetchShopRecordsFromFirestore(sinceMs);
        if (docs.length > 0 || sinceMs === 0) {
          setState((prev) => {
            const { merged, appliedCount: applied } = mergeCloudDocsIntoState(prev, docs, fbUid);
            if (applied === 0 && sinceMs > 0) return prev;
            return {
              ...merged,
              settings: {
                ...merged.settings,
                lastCloudSyncAt: Date.now(),
              },
            };
          });
        }
        if (docs.length > 0) {
          notices.push(`↓${docs.length} cloud`);
        }
      }

      if (notices.length > 0) {
        setSyncNotice(notices.join(' • '));
      } else if (includePull) {
        setSyncNotice('Up to date');
      }
    } catch (err) {
      setSyncNotice(err instanceof Error ? err.message : 'Sync failed');
    } finally {
      syncInFlightRef.current = false;
      setSyncing(false);
      if (resyncRequestedRef.current) {
        resyncRequestedRef.current = false;
        void executeDeltaPush(false);
      }
    }
  }, []);

  const syncAllNow = useCallback(async () => {
    await executeDeltaPush(true);
  }, [executeDeltaPush]);

  const pullCloudOnly = useCallback(async () => {
    setSyncing(true);
    try {
      const { uid: fbUid, docs } = await fetchShopRecordsFromFirestore(0);
      setState((prev) => {
        const { merged } = mergeCloudDocsIntoState(prev, docs, fbUid);
        return {
          ...merged,
          settings: {
            ...merged.settings,
            lastCloudSyncAt: Date.now(),
          },
        };
      });
      setSyncNotice(`Pulled ${docs.length} records from Firebase`);
    } catch (err) {
      setSyncNotice(err instanceof Error ? err.message : 'Pull failed');
    } finally {
      setSyncing(false);
    }
  }, []);

  // Immediate ~350ms debounced delta push whenever any PENDING mutation enters syncQueue while online
  const pendingQueuedCount = state.syncQueue.filter((q) => q.status === 'PENDING').length;
  const hasSheetsUrl = Boolean(state.settings.appsScriptUrl);
  useEffect(() => {
    if (!loaded || !isOnline || pendingQueuedCount === 0) return;
    if (!firebaseUser && !hasSheetsUrl) return;

    if (autoPushTimerRef.current !== null) {
      window.clearTimeout(autoPushTimerRef.current);
    }
    autoPushTimerRef.current = window.setTimeout(() => {
      autoPushTimerRef.current = null;
      void executeDeltaPush(false);
    }, 350);

    return () => {
      if (autoPushTimerRef.current !== null) {
        window.clearTimeout(autoPushTimerRef.current);
        autoPushTimerRef.current = null;
      }
    };
  }, [loaded, isOnline, pendingQueuedCount, firebaseUser?.uid, hasSheetsUrl, executeDeltaPush]);

  // Real-time Firestore onSnapshot docChanges() listener for instant phone -> web updates (< 1s)
  // Skips unnecessary upfront getDocs pulls when nothing changed locally and already synced before.
  useEffect(() => {
    if (!loaded || !isOnline || !firebaseUser) return;

    const snapshot = stateRef.current;
    const pendingNow = snapshot.syncQueue.filter((q) => q.status === 'PENDING').length;
    const decision = decideAutoSync({
      loaded,
      isOnline,
      hasFirebaseUser: true,
      hasSheetsUrl: Boolean(snapshot.settings.appsScriptUrl),
      pendingCount: pendingNow,
      forceManualSync: false,
      lastCloudSyncAt: snapshot.settings.lastCloudSyncAt,
    });
    if (decision.shouldRun) {
      void executeDeltaPush(decision.shouldPull);
    }

    const unsubscribe = subscribeShopRecordsDelta(
      (changedDocs) => {
        setState((prev) => {
          const res = mergeCloudDocsIntoState(prev, changedDocs, firebaseUser.uid);
          if (res.appliedCount > 0) {
            queueMicrotask(() => setSyncNotice(`Live synced ↓${res.appliedCount}`));
            return res.merged;
          }
          return prev;
        });
      },
      (err) => {
        setSyncNotice(`Live sync error: ${err.message}`);
      }
    );

    return () => unsubscribe();
  }, [loaded, isOnline, firebaseUser?.uid, executeDeltaPush]);

  const currentAccount =
    (state.accounts ?? []).find((a) => a.uuid === currentAccountUuid && a.isActive) ?? null;

  return {
    state,
    loaded,
    isOnline,
    firebaseUser,
    currentAccount,
    syncing,
    syncNotice,
    setSyncNotice,
    pendingSyncCount: state.syncQueue.filter((q) => q.status !== 'SYNCED').length,
    upsertProduct,
    deleteProduct,
    adjustStock,
    completeSale,
    addCustomer,
    collectCustomerDue,
    addSupplier,
    paySupplier,
    addCashBookManual,
    addExpense,
    deleteExpense,
    upsertTallyPerson,
    deleteTallyPerson,
    addTallyEntry,
    deleteTallyEntry,
    updateSettings,
    saveShopProfile,
    setInvoiceLanguage,
    updateInventoryThresholdSettings,
    restoreState,
    loginWithPassword,
    loginWithPin,
    loginWithGoogle,
    logoutAccount,
    changeOwnPassword,
    saveStaffAccount,
    deleteStaffAccount,
    syncAllNow,
    pullCloudOnly,
  };
}
