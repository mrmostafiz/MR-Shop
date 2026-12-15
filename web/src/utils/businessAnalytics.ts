import type { ShopState, TallyEntry } from '../types';

export interface ShopAiContextSummary {
  promptContext: string;
  todaySalesTotal: number;
  todayNetProfit: number;
  totalCustomerDue: number;
  tallyNetReceivable: number;
  lowStockCount: number;
}

export interface TallyRunningRow {
  entry: TallyEntry;
  runningBalance: number;
}

export function computeTallyEntriesWithBalance(
  entries: TallyEntry[],
  personUuid: string
): TallyRunningRow[] {
  const chronological = entries
    .filter((e) => e.personUuid === personUuid)
    .slice()
    .sort((a, b) => a.entryDate - b.entryDate || a.createdAt - b.createdAt);

  let running = 0;
  const rows: TallyRunningRow[] = [];
  for (const entry of chronological) {
    running += entry.entryType === 'GIVEN' ? entry.amount : -entry.amount;
    rows.push({ entry, runningBalance: running });
  }
  return rows.reverse();
}

function fmtMoney(v: number): string {
  const safe = Number.isFinite(v) ? v : 0;
  return safe.toLocaleString('en-US', {
    minimumFractionDigits: safe % 1 === 0 ? 0 : 2,
    maximumFractionDigits: 2,
  });
}

function startOfDayMs(nowMs: number): number {
  const d = new Date(nowMs);
  d.setHours(0, 0, 0, 0);
  return d.getTime();
}

function startOfDaysAgoMs(nowMs: number, daysBack: number): number {
  const d = new Date(nowMs);
  d.setDate(d.getDate() - daysBack);
  d.setHours(0, 0, 0, 0);
  return d.getTime();
}

function startOfMonthMs(nowMs: number): number {
  const d = new Date(nowMs);
  d.setDate(1);
  d.setHours(0, 0, 0, 0);
  return d.getTime();
}

function fmtStamp(ts: number): string {
  return new Date(ts).toLocaleString('en-GB', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function buildBusinessContext(
  state: ShopState,
  nowMs: number = Date.now(),
  options: { canViewProfit?: boolean } = {}
): ShopAiContextSummary {
  const canViewProfit = options.canViewProfit !== false;
  const todayStart = startOfDayMs(nowMs);
  const sevenDaysStart = startOfDaysAgoMs(nowMs, 6);
  const monthStart = startOfMonthMs(nowMs);

  const todaySales = state.sales.filter((s) => s.saleDate >= todayStart);
  const weekSales = state.sales.filter((s) => s.saleDate >= sevenDaysStart);
  const monthSales = state.sales.filter((s) => s.saleDate >= monthStart);

  const todayExpenses = state.expenses.filter((e) => e.expenseDate >= todayStart);
  const weekExpenses = state.expenses.filter((e) => e.expenseDate >= sevenDaysStart);
  const monthExpenses = state.expenses.filter((e) => e.expenseDate >= monthStart);

  const todaySalesTotal = todaySales.reduce((sum, s) => sum + s.grandTotal, 0);
  const todayGrossProfit = todaySales.reduce((sum, s) => sum + s.grossProfit, 0);
  const todayExpenseTotal = todayExpenses.reduce((sum, e) => sum + e.amount, 0);
  const todayNetProfit = todayGrossProfit - todayExpenseTotal;

  const weekSalesTotal = weekSales.reduce((sum, s) => sum + s.grandTotal, 0);
  const weekNetProfit =
    weekSales.reduce((sum, s) => sum + s.grossProfit, 0) -
    weekExpenses.reduce((sum, e) => sum + e.amount, 0);

  const monthSalesTotal = monthSales.reduce((sum, s) => sum + s.grandTotal, 0);
  const monthExpenseTotal = monthExpenses.reduce((sum, e) => sum + e.amount, 0);
  const monthNetProfit =
    monthSales.reduce((sum, s) => sum + s.grossProfit, 0) - monthExpenseTotal;

  const allTimeSalesTotal = state.sales.reduce((sum, s) => sum + s.grandTotal, 0);
  const allTimeExpenseTotal = state.expenses.reduce((sum, e) => sum + e.amount, 0);
  const allTimeNetProfit =
    state.sales.reduce((sum, s) => sum + s.grossProfit, 0) - allTimeExpenseTotal;

  const activeProducts = state.products.filter((p) => p.status === 'ACTIVE');
  const totalStockQty = activeProducts.reduce((sum, p) => sum + Math.max(0, p.currentStock), 0);
  const stockPurchaseValue = activeProducts.reduce(
    (sum, p) => sum + p.purchasePrice * Math.max(0, p.currentStock),
    0
  );
  const stockSaleValue = activeProducts.reduce(
    (sum, p) => sum + p.sellingPrice * Math.max(0, p.currentStock),
    0
  );

  const shopDefaultThreshold = Math.max(
    1,
    Math.trunc(state.settings.defaultMinStockThreshold || 5)
  );
  const lowStockItems = activeProducts
    .map((p) => {
      const minLimit = state.settings.useGlobalMinStockThreshold
        ? shopDefaultThreshold
        : p.minStockAlert > 0
          ? p.minStockAlert
          : shopDefaultThreshold;
      return p.currentStock <= minLimit ? { product: p, minLimit } : null;
    })
    .filter((x): x is { product: ShopState['products'][number]; minLimit: number } => x !== null)
    .sort((a, b) => a.product.currentStock - b.product.currentStock);

  const lowStockLines = lowStockItems
    .slice(0, 15)
    .map((x) => `${x.product.name} (stock=${x.product.currentStock}, min=${x.minLimit})`)
    .join('; ');

  const topProdMap = new Map<string, { qty: number; rev: number }>();
  for (const sale of state.sales) {
    for (const item of sale.items) {
      const prev = topProdMap.get(item.productName) ?? { qty: 0, rev: 0 };
      topProdMap.set(item.productName, {
        qty: prev.qty + item.quantity,
        rev: prev.rev + item.lineTotal,
      });
    }
  }
  const topProducts = Array.from(topProdMap.entries())
    .sort((a, b) => b[1].rev - a[1].rev)
    .slice(0, 8)
    .map(([name, val]) => `${name} (${val.qty} sold, BDT ${fmtMoney(val.rev)})`)
    .join('; ');

  const activeCustomers = state.customers.filter((c) => c.isActive);
  const totalCustomerDue = activeCustomers.reduce((sum, c) => sum + Math.max(0, c.totalDue), 0);
  const topCustomerDues = activeCustomers
    .filter((c) => c.totalDue > 0)
    .sort((a, b) => b.totalDue - a.totalDue)
    .slice(0, 10)
    .map((c) => `${c.name}${c.phone ? ` (${c.phone})` : ''}: BDT ${fmtMoney(c.totalDue)}`)
    .join('; ');

  const totalSupplierDue = state.suppliers.reduce((sum, s) => sum + Math.max(0, s.totalDue), 0);
  const topSupplierDues = state.suppliers
    .filter((s) => s.totalDue > 0)
    .sort((a, b) => b.totalDue - a.totalDue)
    .slice(0, 8)
    .map((s) => `${s.name}: BDT ${fmtMoney(s.totalDue)}`)
    .join('; ');

  const cashBalance = state.cashBook.length > 0 ? state.cashBook[0].balanceAfter : 0;

  const expCatMap = new Map<string, number>();
  for (const exp of monthExpenses) {
    const key = exp.category || 'Other';
    expCatMap.set(key, (expCatMap.get(key) ?? 0) + exp.amount);
  }
  const expenseByCategory = Array.from(expCatMap.entries())
    .sort((a, b) => b[1] - a[1])
    .slice(0, 6)
    .map(([cat, amt]) => `${cat}: BDT ${fmtMoney(amt)}`)
    .join('; ');

  const tallyReceivable = state.tallyPersons
    .filter((p) => p.netBalance > 0)
    .reduce((sum, p) => sum + p.netBalance, 0);
  const tallyAdvance = state.tallyPersons
    .filter((p) => p.netBalance < 0)
    .reduce((sum, p) => sum + -p.netBalance, 0);
  const tallyNetReceivable = tallyReceivable - tallyAdvance;

  const tallyPersonLines = state.tallyPersons
    .slice()
    .sort((a, b) => Math.abs(b.netBalance) - Math.abs(a.netBalance))
    .slice(0, 15)
    .map((p) => {
      const status =
        p.netBalance > 0
          ? `Receivable BDT ${fmtMoney(p.netBalance)}`
          : p.netBalance < 0
            ? `Advance/Payable BDT ${fmtMoney(-p.netBalance)}`
            : 'Settled BDT 0';
      const meta = [p.phone, p.address].filter(Boolean).join(', ');
      return `${p.name}${meta ? ` (${meta})` : ''}: ${status} [Given=${fmtMoney(p.totalGiven)}, Received=${fmtMoney(p.totalReceived)}]`;
    })
    .join('; ');

  const recentTallyEntries = state.tallyEntries
    .slice()
    .sort((a, b) => b.entryDate - a.entryDate)
    .slice(0, 15)
    .map((e) => {
      const sign = e.entryType === 'GIVEN' ? 'GIVEN/CREDIT' : 'RECEIVED/PAID';
      return `${fmtStamp(e.entryDate)} | ${e.personName} | ${sign} BDT ${fmtMoney(e.amount)} | Purpose: ${e.purpose || 'No purpose'}`;
    })
    .join('; ');

  const recentSalesLines = state.sales
    .slice()
    .sort((a, b) => b.saleDate - a.saleDate)
    .slice(0, 10)
    .map((s) => {
      const itemNames = s.items
        .slice(0, 3)
        .map((i) => i.productName)
        .join(',');
      return `${s.invoiceNumber} (${fmtStamp(s.saleDate)}): ${s.customerName} | Total=${fmtMoney(s.grandTotal)}, Paid=${fmtMoney(s.paidAmount)}, Due=${fmtMoney(s.dueAmount)}${itemNames ? ` [${itemNames}]` : ''}`;
    })
    .join('; ');

  const lines = [
    '=== MR SHOP LIVE BUSINESS SNAPSHOT ===',
    `Generated At: ${fmtStamp(nowMs)}`,
    `Shop Name: ${state.settings.shopName}`,
    state.settings.shopAddress ? `Address: ${state.settings.shopAddress}` : '',
    `Preferred App Language: ${state.settings.language === 'bn' ? 'Bangla (বাংলা)' : 'English'}`,
    '',
    '1. SALES & PROFIT SUMMARY (Currency: BDT / ৳):',
    canViewProfit
      ? `- Today (${todaySales.length} invoices): Sales=৳${fmtMoney(todaySalesTotal)}, GrossProfit=৳${fmtMoney(todayGrossProfit)}, Expenses=৳${fmtMoney(todayExpenseTotal)}, NetProfit=৳${fmtMoney(todayNetProfit)}`
      : `- Today (${todaySales.length} invoices): Sales=৳${fmtMoney(todaySalesTotal)}, Expenses=৳${fmtMoney(todayExpenseTotal)}`,
    canViewProfit
      ? `- Last 7 Days (${weekSales.length} invoices): Sales=৳${fmtMoney(weekSalesTotal)}, NetProfit=৳${fmtMoney(weekNetProfit)}`
      : `- Last 7 Days (${weekSales.length} invoices): Sales=৳${fmtMoney(weekSalesTotal)}`,
    canViewProfit
      ? `- This Month (${monthSales.length} invoices): Sales=৳${fmtMoney(monthSalesTotal)}, Expenses=৳${fmtMoney(monthExpenseTotal)}, NetProfit=৳${fmtMoney(monthNetProfit)}`
      : `- This Month (${monthSales.length} invoices): Sales=৳${fmtMoney(monthSalesTotal)}, Expenses=৳${fmtMoney(monthExpenseTotal)}`,
    canViewProfit
      ? `- All Time (${state.sales.length} invoices): Sales=৳${fmtMoney(allTimeSalesTotal)}, Expenses=৳${fmtMoney(allTimeExpenseTotal)}, NetProfit=৳${fmtMoney(allTimeNetProfit)}`
      : `- All Time (${state.sales.length} invoices): Sales=৳${fmtMoney(allTimeSalesTotal)}, Expenses=৳${fmtMoney(allTimeExpenseTotal)}`,
    `- Current Cash Book Balance: ৳${fmtMoney(cashBalance)}`,
    '',
    '2. INVENTORY & STOCK:',
    canViewProfit
      ? `- Active Products: ${activeProducts.length} | Total Stock Units: ${totalStockQty} | Stock Purchase Value: ৳${fmtMoney(stockPurchaseValue)} | Stock Sale Value: ৳${fmtMoney(stockSaleValue)}`
      : `- Active Products: ${activeProducts.length} | Total Stock Units: ${totalStockQty} | Stock Sale Value: ৳${fmtMoney(stockSaleValue)}`,
    `- Low/Out-of-Stock Alerts (${lowStockItems.length}): ${lowStockLines || 'None (all stock healthy)'}`,
    `- Top Selling Products: ${topProducts || 'No sales items yet'}`,
    '',
    '3. CUSTOMER & SUPPLIER DUES:',
    `- Customers (${activeCustomers.length}): Total Customer Due=৳${fmtMoney(totalCustomerDue)}`,
    topCustomerDues ? `  Top Customer Dues: ${topCustomerDues}` : '',
    `- Suppliers (${state.suppliers.length}): Total Supplier Payable=৳${fmtMoney(totalSupplierDue)}`,
    topSupplierDues ? `  Top Supplier Dues: ${topSupplierDues}` : '',
    '',
    '4. TALLY KHATA (PERSONAL LEDGER):',
    `- Total Persons: ${state.tallyPersons.length} | Total Entries: ${state.tallyEntries.length} | Total Receivable (পাবো)=৳${fmtMoney(tallyReceivable)} | Total Advance/Payable (দেবো)=৳${fmtMoney(tallyAdvance)} | Net Receivable=৳${fmtMoney(tallyNetReceivable)}`,
    tallyPersonLines ? `  Persons: ${tallyPersonLines}` : '',
    recentTallyEntries
      ? `  Recent Tally Entries (Date & Time | Person | Type | Purpose): ${recentTallyEntries}`
      : '',
    '',
    '5. THIS MONTH EXPENSE CATEGORIES:',
    `- ${expenseByCategory || 'No expenses this month'}`,
    '',
    '6. RECENT SALES:',
    `- ${recentSalesLines || 'No recent sales'}`,
  ].filter((line, idx, arr) => !(line === '' && idx > 0 && arr[idx - 1] === ''));

  return {
    promptContext: lines.join('\n'),
    todaySalesTotal,
    todayNetProfit,
    totalCustomerDue,
    tallyNetReceivable,
    lowStockCount: lowStockItems.length,
  };
}
