import { useCallback, useEffect, useRef, useState } from 'react';
import { createDefaultState, loadShopState, saveShopState } from '../db/storage';
import {
  pullShopRecordsFromFirestore,
  pushSyncQueueToFirestore,
  firebaseAuth,
} from '../sync/firebase';
import { syncBatchToAppsScript } from '../sync/appsScript';
import type {
  CashBookEntry,
  Customer,
  EntityType,
  Expense,
  Payment,
  Product,
  Sale,
  SaleItem,
  ShopSettings,
  ShopState,
  StockMovement,
  Supplier,
  SyncQueueEvent,
} from '../types';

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
  return [
    ...queue,
    {
      eventUuid: uid(),
      entityType,
      entityUuid,
      operation,
      payloadJson: JSON.stringify(payload),
      userId,
      status: 'PENDING',
      retryCount: 0,
      lastError: '',
      createdAt: now,
      updatedAt: now,
    },
  ];
}

export function useShopStore() {
  const [state, setState] = useState<ShopState>(createDefaultState);
  const [loaded, setLoaded] = useState(false);
  const [isOnline, setIsOnline] = useState<boolean>(() => navigator.onLine);
  const [syncing, setSyncing] = useState(false);
  const [syncNotice, setSyncNotice] = useState<string>('');
  const stateRef = useRef(state);
  stateRef.current = state;

  useEffect(() => {
    loadShopState().then((initial) => {
      setState(initial);
      setLoaded(true);
    });
  }, []);

  useEffect(() => {
    if (!loaded) return;
    saveShopState(state);
  }, [state, loaded]);

  useEffect(() => {
    const onOnline = () => setIsOnline(true);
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
      discountAmount: number;
      paidAmount: number;
      paymentMethod: string;
      customPaymentMethod: string;
      notes: string;
    }): Sale | null => {
      if (params.cart.length === 0) return null;
      let createdSale: Sale | null = null;

      setState((prev) => {
        const now = Date.now();
        const saleUuid = uid();
        const invoiceNumber = `INV-${new Date(now).toISOString().slice(2, 10).replace(/-/g, '')}-${String(prev.sales.length + 1).padStart(4, '0')}`;
        const customer =
          prev.customers.find((c) => c.uuid === params.customerUuid) ?? prev.customers[0];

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

        const sale: Sale = {
          uuid: saleUuid,
          invoiceNumber,
          customerUuid: customer?.uuid ?? '',
          customerName: customer?.name ?? 'Walk-in',
          customerPhone: customer?.phone ?? '',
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
          userId: prev.settings.operatorName,
          userName: prev.settings.operatorName,
          saleDate: now,
          createdAt: now,
          updatedAt: now,
          items,
          syncStatus: 'PENDING',
        };
        createdSale = sale;

        let queue = prev.syncQueue;
        const newMovements: StockMovement[] = [];
        const updatedProducts = prev.products.map((prod) => {
          const cartLine = params.cart.find((l) => l.product.uuid === prod.uuid);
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
        if (customer) {
          const updatedCustomer: Customer = {
            ...customer,
            totalPurchase: customer.totalPurchase + grandTotal,
            totalPaid: customer.totalPaid + paid,
            totalDue: customer.totalDue + due,
            updatedAt: now,
            syncStatus: 'PENDING',
          };
          updatedCustomers = prev.customers.map((c) => (c.uuid === customer.uuid ? updatedCustomer : c));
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
            partyUuid: customer?.uuid ?? '',
            partyName: customer?.name ?? 'Walk-in',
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
            description: `${invoiceNumber} (${customer?.name ?? 'Walk-in'})`,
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

      return createdSale;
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

  const updateSettings = useCallback((patch: Partial<ShopSettings>) => {
    setState((prev) => ({
      ...prev,
      settings: { ...prev.settings, ...patch },
    }));
  }, []);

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
    }));
  }, []);

  const syncAllNow = useCallback(async () => {
    if (!navigator.onLine) {
      setSyncNotice('Offline — changes saved locally');
      return;
    }
    const snapshot = stateRef.current;
    const pending = snapshot.syncQueue.filter((q) => q.status !== 'SYNCED');
    setSyncing(true);
    setSyncNotice('');
    try {
      const acceptedSet = new Set<string>();
      const notices: string[] = [];

      if (firebaseAuth.currentUser && pending.length > 0) {
        const fbRes = await pushSyncQueueToFirestore(pending.slice(0, 25));
        fbRes.acceptedUuids.forEach((id) => acceptedSet.add(id));
        if (fbRes.acceptedUuids.length > 0) {
          notices.push(`Firebase: ${fbRes.acceptedUuids.length} synced`);
        }
      }

      if (snapshot.settings.appsScriptUrl && pending.length > 0) {
        const gsRes = await syncBatchToAppsScript(
          snapshot.settings.appsScriptUrl,
          snapshot.settings.spreadsheetId,
          pending.slice(0, 25)
        );
        if (gsRes.success) {
          gsRes.acceptedUuids.forEach((id) => acceptedSet.add(id));
          notices.push(`Sheets: ${gsRes.acceptedUuids.length} synced`);
        } else if (gsRes.error) {
          notices.push(`Sheets: ${gsRes.error}`);
        }
      }

      if (acceptedSet.size > 0) {
        setState((prev) => ({
          ...prev,
          syncQueue: prev.syncQueue.filter((q) => !acceptedSet.has(q.eventUuid)),
          settings: { ...prev.settings, lastCloudSyncAt: Date.now() },
        }));
      }

      if (firebaseAuth.currentUser) {
        const pull = await pullShopRecordsFromFirestore(stateRef.current);
        setState(pull.merged);
        notices.push(`Pulled ${pull.pulledCount} cloud records`);
      }

      setSyncNotice(notices.join(' • ') || 'Up to date');
    } catch (err) {
      setSyncNotice(err instanceof Error ? err.message : 'Sync failed');
    } finally {
      setSyncing(false);
    }
  }, []);

  const pullCloudOnly = useCallback(async () => {
    setSyncing(true);
    try {
      const pull = await pullShopRecordsFromFirestore(stateRef.current);
      setState(pull.merged);
      setSyncNotice(`Pulled ${pull.pulledCount} records from Firebase`);
    } catch (err) {
      setSyncNotice(err instanceof Error ? err.message : 'Pull failed');
    } finally {
      setSyncing(false);
    }
  }, []);

  return {
    state,
    loaded,
    isOnline,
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
    updateSettings,
    restoreState,
    syncAllNow,
    pullCloudOnly,
  };
}
