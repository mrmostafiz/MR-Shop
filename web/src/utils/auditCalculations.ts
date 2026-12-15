import type { Expense, Product, Sale, StockMovement } from '../types.ts';

export interface AuditStockRow {
  productUuid: string;
  productName: string;
  sku: string;
  stockedQty: number;
  purchasePrice: number;
  linePurchaseTotal: number;
}

export interface AuditReportData {
  startMs: number;
  endMs: number;
  stockedRows: AuditStockRow[];
  totalStockUnits: number;
  totalStockPurchaseValue: number;
  totalSales: number;
  totalPurchases: number;
  totalExpenses: number;
  grossProfit: number;
  netProfit: number;
  salesCount: number;
}

export interface CompletedMonthPeriod {
  periodKey: string; // YYYY-MM e.g. 2026-11
  folderName: string; // MMMM yyyy e.g. November 2026
  fileName: string; // Audit_Report_November_2026.pdf
  startMs: number;
  endMs: number;
}

const PURCHASE_MOVEMENT_TYPES = new Set(['PURCHASE', 'STOCK_IN', 'OPENING']);

const MONTH_NAMES_EN = [
  'January',
  'February',
  'March',
  'April',
  'May',
  'June',
  'July',
  'August',
  'September',
  'October',
  'November',
  'December',
];

export function computeAuditReport(params: {
  products: Product[];
  sales: Sale[];
  stockMovements: StockMovement[];
  expenses: Expense[];
  startMs: number;
  endMs: number;
}): AuditReportData {
  const { products, sales, stockMovements, expenses, startMs, endMs } = params;

  const stockedRows: AuditStockRow[] = products
    .filter((p) => Number(p.currentStock) > 0)
    .slice()
    .sort((a, b) => a.name.toLowerCase().localeCompare(b.name.toLowerCase()))
    .map((p) => {
      const stockedQty = Number(p.currentStock) || 0;
      const purchasePrice = Math.max(0, Number(p.purchasePrice) || 0);
      return {
        productUuid: p.uuid,
        productName: p.name,
        sku: p.sku,
        stockedQty,
        purchasePrice,
        linePurchaseTotal: stockedQty * purchasePrice,
      };
    });

  const totalStockUnits = stockedRows.reduce((sum, r) => sum + r.stockedQty, 0);
  const totalStockPurchaseValue = stockedRows.reduce((sum, r) => sum + r.linePurchaseTotal, 0);

  const periodSales = sales.filter((s) => s.saleDate >= startMs && s.saleDate <= endMs);
  const totalSales = periodSales.reduce((sum, s) => sum + (Number(s.grandTotal) || 0), 0);
  const grossProfit = periodSales.reduce((sum, s) => sum + (Number(s.grossProfit) || 0), 0);

  const totalPurchases = stockMovements
    .filter(
      (m) =>
        m.createdAt >= startMs &&
        m.createdAt <= endMs &&
        PURCHASE_MOVEMENT_TYPES.has(String(m.movementType ?? '').toUpperCase())
    )
    .reduce(
      (sum, m) =>
        sum + Math.abs(Number(m.quantityDelta) || 0) * Math.max(0, Number(m.unitCost) || 0),
      0
    );

  const totalExpenses = expenses
    .filter((e) => e.expenseDate >= startMs && e.expenseDate <= endMs)
    .reduce((sum, e) => sum + Math.max(0, Number(e.amount) || 0), 0);

  const netProfit = grossProfit - totalExpenses;

  return {
    startMs,
    endMs,
    stockedRows,
    totalStockUnits,
    totalStockPurchaseValue,
    totalSales,
    totalPurchases,
    totalExpenses,
    grossProfit,
    netProfit,
    salesCount: periodSales.length,
  };
}

export function getLastOneMonthRange(nowMs = Date.now()): { startMs: number; endMs: number } {
  const end = new Date(nowMs);
  end.setHours(23, 59, 59, 999);
  const start = new Date(nowMs);
  start.setMonth(start.getMonth() - 1);
  start.setHours(0, 0, 0, 0);
  return { startMs: start.getTime(), endMs: end.getTime() };
}

export function formatPeriodDateInput(ms: number): string {
  const d = new Date(ms);
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

export function parseStartOfDayInput(dateStr: string): number {
  const [y, m, d] = dateStr.split('-').map(Number);
  if (!y || !m || !d) return Date.now();
  return new Date(y, m - 1, d, 0, 0, 0, 0).getTime();
}

export function parseEndOfDayInput(dateStr: string): number {
  const [y, m, d] = dateStr.split('-').map(Number);
  if (!y || !m || !d) return Date.now();
  return new Date(y, m - 1, d, 23, 59, 59, 999).getTime();
}

export function completedMonthsNeedingReport(params: {
  nowMs: number;
  earliestActivityMs: number;
  uploadedPeriods: ReadonlySet<string> | readonly string[];
}): CompletedMonthPeriod[] {
  const uploaded =
    params.uploadedPeriods instanceof Set
      ? params.uploadedPeriods
      : new Set(params.uploadedPeriods);

  const nowDate = new Date(params.nowMs);
  const currentYear = nowDate.getFullYear();
  const currentMonthIdx = nowDate.getMonth(); // 0-11

  const lastCompletedTotalMonths = currentYear * 12 + currentMonthIdx - 1;
  const minAllowedTotalMonths = lastCompletedTotalMonths - 11;

  let earliestTotalMonths = lastCompletedTotalMonths;
  if (params.earliestActivityMs > 0) {
    const ed = new Date(params.earliestActivityMs);
    earliestTotalMonths = ed.getFullYear() * 12 + ed.getMonth();
  }

  let startTotalMonths = earliestTotalMonths;
  if (startTotalMonths > lastCompletedTotalMonths) {
    startTotalMonths = lastCompletedTotalMonths;
  } else if (startTotalMonths < minAllowedTotalMonths) {
    startTotalMonths = minAllowedTotalMonths;
  }

  const out: CompletedMonthPeriod[] = [];
  for (let tm = startTotalMonths; tm <= lastCompletedTotalMonths; tm++) {
    const year = Math.floor(tm / 12);
    const monthIdx = ((tm % 12) + 12) % 12;
    const key = `${year}-${String(monthIdx + 1).padStart(2, '0')}`;
    if (uploaded.has(key)) continue;

    const startMs = new Date(year, monthIdx, 1, 0, 0, 0, 0).getTime();
    const endMs = new Date(year, monthIdx + 1, 0, 23, 59, 59, 999).getTime();
    const monthName = MONTH_NAMES_EN[monthIdx] ?? 'Month';
    out.push({
      periodKey: key,
      folderName: `${monthName} ${year}`,
      fileName: `Audit_Report_${monthName}_${year}.pdf`,
      startMs,
      endMs,
    });
  }
  return out;
}
