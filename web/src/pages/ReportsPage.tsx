import { useMemo, useState } from 'react';
import { Download, Printer } from 'lucide-react';
import { downloadCsv } from '../db/storage';
import { formatBdt, localizePaymentMethod, type WebStrings } from '../i18n/strings';
import type { ShopAccount, ShopState } from '../types';
import { hasPermission } from '../utils/rolePermissions';

interface Props {
  state: ShopState;
  currentAccount: ShopAccount | null;
  t: WebStrings;
}

type RangeKey = 'today' | '7d' | 'month' | 'all';

export function ReportsPage({ state, currentAccount, t }: Props) {
  const canViewProfit = hasPermission(currentAccount, 'VIEW_PROFIT');
  const [range, setRange] = useState<RangeKey>('month');

  const cutoff = useMemo(() => {
    const now = new Date();
    if (range === 'today') {
      now.setHours(0, 0, 0, 0);
      return now.getTime();
    }
    if (range === '7d') return Date.now() - 7 * 86400_000;
    if (range === 'month') {
      return new Date(now.getFullYear(), now.getMonth(), 1).getTime();
    }
    return 0;
  }, [range]);

  const sales = useMemo(
    () => state.sales.filter((s) => s.saleDate >= cutoff),
    [state.sales, cutoff]
  );
  const expenses = useMemo(
    () => state.expenses.filter((e) => e.expenseDate >= cutoff),
    [state.expenses, cutoff]
  );

  const {
    totalSales,
    totalCogs,
    grossProfit,
    totalExpenses,
    netProfit,
    totalCollected,
    totalDue,
    byMethod,
  } = useMemo(() => {
    let sTotal = 0;
    let cogs = 0;
    let gProfit = 0;
    let collected = 0;
    let due = 0;
    const methodMap = new Map<string, number>();

    for (let i = 0; i < sales.length; i++) {
      const s = sales[i];
      sTotal += s.grandTotal;
      cogs += s.totalPurchaseCost;
      gProfit += s.grossProfit;
      collected += s.paidAmount;
      due += s.dueAmount;
      const label = localizePaymentMethod(
        s.paymentMethod || 'CASH',
        s.customPaymentMethod,
        state.settings.language
      );
      methodMap.set(label, (methodMap.get(label) ?? 0) + s.paidAmount);
    }

    let expTotal = 0;
    for (let i = 0; i < expenses.length; i++) {
      expTotal += expenses[i].amount;
    }

    return {
      totalSales: sTotal,
      totalCogs: cogs,
      grossProfit: gProfit,
      totalExpenses: expTotal,
      netProfit: gProfit - expTotal,
      totalCollected: collected,
      totalDue: due,
      byMethod: Array.from(methodMap.entries()),
    };
  }, [sales, expenses, state.settings.language]);

  function handleExportSalesCsv() {
    const headers = canViewProfit
      ? ['Invoice', 'Customer', 'Subtotal', 'Discount', 'GrandTotal', 'Paid', 'Due', 'Profit', 'Method', 'Date']
      : ['Invoice', 'Customer', 'Subtotal', 'Discount', 'GrandTotal', 'Paid', 'Due', 'Method', 'Date'];
    downloadCsv(
      `mr-shop-report-${range}.csv`,
      headers,
      sales.map((s) =>
        canViewProfit
          ? [
              s.invoiceNumber,
              s.customerName,
              s.subtotal,
              s.discountAmount,
              s.grandTotal,
              s.paidAmount,
              s.dueAmount,
              s.grossProfit,
              s.customPaymentMethod || s.paymentMethod,
              new Date(s.saleDate).toISOString(),
            ]
          : [
              s.invoiceNumber,
              s.customerName,
              s.subtotal,
              s.discountAmount,
              s.grandTotal,
              s.paidAmount,
              s.dueAmount,
              s.customPaymentMethod || s.paymentMethod,
              new Date(s.saleDate).toISOString(),
            ]
      )
    );
  }

  return (
    <div className="space-y-5">
      <div className="no-print flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-gray-200 bg-white p-3.5 shadow-sm">
        <div className="flex flex-wrap gap-2">
          {(
            [
              ['today', t.dateFilterToday],
              ['7d', t.dateFilter7Days],
              ['month', t.dateFilterMonth],
              ['all', t.dateFilterAll],
            ] as Array<[RangeKey, string]>
          ).map(([key, label]) => (
            <button
              key={key}
              onClick={() => setRange(key)}
              className={`rounded-xl px-3.5 py-2 text-xs font-bold ${
                range === key
                  ? 'bg-[#1565C0] text-white'
                  : 'border border-gray-200 bg-white text-gray-700 hover:bg-gray-50'
              }`}
            >
              {label}
            </button>
          ))}
        </div>

        <div className="flex gap-2">
          <button
            onClick={handleExportSalesCsv}
            className="flex items-center gap-1.5 rounded-xl border border-gray-200 bg-white px-3.5 py-2 text-xs font-bold text-gray-700 hover:bg-gray-50"
          >
            <Download className="h-4 w-4" />
            {t.exportCsv}
          </button>
          <button
            onClick={() => window.print()}
            className="flex items-center gap-1.5 rounded-xl bg-[#0D2B5C] px-3.5 py-2 text-xs font-bold text-white"
          >
            <Printer className="h-4 w-4" />
            {t.printInvoice}
          </button>
        </div>
      </div>

      <div
        className={`grid grid-cols-1 gap-4 sm:grid-cols-2 ${
          canViewProfit ? 'lg:grid-cols-4' : 'lg:grid-cols-2'
        }`}
      >
        <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
          <p className="text-xs text-gray-500">{t.totalSales}</p>
          <p className="mt-1 font-mono-num text-xl font-extrabold text-[#1565C0]">
            {formatBdt(totalSales)}
          </p>
          <p className="mt-1 text-[11px] text-gray-400">
            {sales.length} invoices • Paid: {formatBdt(totalCollected)} • Due: {formatBdt(totalDue)}
          </p>
        </div>
        {canViewProfit && (
          <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
            <p className="text-xs text-gray-500">{t.purchaseCost}</p>
            <p className="mt-1 font-mono-num text-xl font-extrabold text-gray-800">
              {formatBdt(totalCogs)}
            </p>
            <p className="mt-1 text-[11px] text-gray-400">
              {t.grossProfit}: {formatBdt(grossProfit)}
            </p>
          </div>
        )}
        <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
          <p className="text-xs text-gray-500">{t.totalExpenses}</p>
          <p className="mt-1 font-mono-num text-xl font-extrabold text-[#E02424]">
            {formatBdt(totalExpenses)}
          </p>
          <p className="mt-1 text-[11px] text-gray-400">{expenses.length} entries</p>
        </div>
        {canViewProfit && (
          <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
            <p className="text-xs text-gray-500">{t.netProfit}</p>
            <p
              className={`mt-1 font-mono-num text-xl font-extrabold ${
                netProfit >= 0 ? 'text-[#0E9F6E]' : 'text-[#E02424]'
              }`}
            >
              {formatBdt(netProfit)}
            </p>
            <p className="mt-1 text-[11px] text-gray-400">
              Paid: {formatBdt(totalCollected)} • Due: {formatBdt(totalDue)}
            </p>
          </div>
        )}
      </div>

      <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm">
        <h3 className="mb-3 text-sm font-extrabold text-[#0D2B5C]">{t.paymentMethod} Breakdown</h3>
        {byMethod.length === 0 ? (
          <p className="text-xs text-gray-500">{t.noSalesYet}</p>
        ) : (
          <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-3">
            {byMethod.map(([method, val]) => (
              <div
                key={method}
                className="flex items-center justify-between rounded-xl bg-gray-50 px-4 py-3 text-xs"
              >
                <span className="font-bold text-gray-800">{method}</span>
                <span className="font-mono-num font-extrabold text-[#1565C0]">{formatBdt(val)}</span>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
