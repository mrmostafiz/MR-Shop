import { AlertTriangle, ArrowUpRight, PackagePlus, Receipt, ShoppingBag, TrendingUp, Wallet } from 'lucide-react';
import { formatBdt, formatDateTime, type WebStrings } from '../i18n/strings';
import type { NavTab, ShopState } from '../types';

interface Props {
  state: ShopState;
  t: WebStrings;
  onNavigate: (tab: NavTab) => void;
}

export function DashboardPage({ state, t, onNavigate }: Props) {
  const startOfToday = new Date();
  startOfToday.setHours(0, 0, 0, 0);
  const todayMs = startOfToday.getTime();

  const todaySales = state.sales
    .filter((s) => s.saleDate >= todayMs)
    .reduce((sum, s) => sum + s.grandTotal, 0);
  const todayGrossProfit = state.sales
    .filter((s) => s.saleDate >= todayMs)
    .reduce((sum, s) => sum + s.grossProfit, 0);
  const todayExpenses = state.expenses
    .filter((e) => e.expenseDate >= todayMs)
    .reduce((sum, e) => sum + e.amount, 0);
  const netProfit = todayGrossProfit - todayExpenses;

  const totalDue = state.customers.reduce((sum, c) => sum + Math.max(0, c.totalDue), 0);
  const lowStockProducts = state.products.filter(
    (p) => p.status === 'ACTIVE' && p.currentStock <= p.minStockAlert
  );
  const cashBalance = state.cashBook.length > 0 ? state.cashBook[0].balanceAfter : 0;

  // Build 7-day chart buckets
  const days = Array.from({ length: 7 }, (_, idx) => {
    const d = new Date(todayMs - (6 - idx) * 86400_000);
    const start = d.getTime();
    const end = start + 86400_000;
    const salesTotal = state.sales
      .filter((s) => s.saleDate >= start && s.saleDate < end)
      .reduce((acc, s) => acc + s.grandTotal, 0);
    const expenseTotal = state.expenses
      .filter((e) => e.expenseDate >= start && e.expenseDate < end)
      .reduce((acc, e) => acc + e.amount, 0);
    return {
      label: d.toLocaleDateString(state.settings.language === 'bn' ? 'bn-BD' : 'en-US', {
        weekday: 'short',
      }),
      salesTotal,
      expenseTotal,
    };
  });
  const chartMax = Math.max(1, ...days.flatMap((d) => [d.salesTotal, d.expenseTotal]));

  return (
    <div className="space-y-5">
      {/* KPI Cards */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold text-gray-500">{t.todaySales}</span>
            <span className="rounded-xl bg-[#DCE8FF] p-2 text-[#1565C0]">
              <ShoppingBag className="h-4 w-4" />
            </span>
          </div>
          <p className="mt-2 font-mono-num text-2xl font-extrabold text-[#0D2B5C]">
            {formatBdt(todaySales)}
          </p>
        </div>

        <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold text-gray-500">{t.netProfit}</span>
            <span className="rounded-xl bg-[#DFF7EE] p-2 text-[#0E9F6E]">
              <TrendingUp className="h-4 w-4" />
            </span>
          </div>
          <p
            className={`mt-2 font-mono-num text-2xl font-extrabold ${
              netProfit >= 0 ? 'text-[#0E9F6E]' : 'text-[#E02424]'
            }`}
          >
            {formatBdt(netProfit)}
          </p>
        </div>

        <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold text-gray-500">{t.totalDue}</span>
            <span className="rounded-xl bg-[#FEF3C7] p-2 text-[#D97706]">
              <Wallet className="h-4 w-4" />
            </span>
          </div>
          <p className="mt-2 font-mono-num text-2xl font-extrabold text-[#D97706]">
            {formatBdt(totalDue)}
          </p>
        </div>

        <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold text-gray-500">{t.lowStockAlerts}</span>
            <span className="rounded-xl bg-[#FDE8E8] p-2 text-[#E02424]">
              <AlertTriangle className="h-4 w-4" />
            </span>
          </div>
          <div className="mt-2 flex items-baseline justify-between">
            <p className="font-mono-num text-2xl font-extrabold text-[#E02424]">
              {lowStockProducts.length}
            </p>
            <span className="text-xs text-gray-500">
              {t.cashBalance}: <strong className="font-mono-num">{formatBdt(cashBalance)}</strong>
            </span>
          </div>
        </div>
      </div>

      {/* Quick Actions */}
      <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
        <h2 className="mb-3 text-sm font-bold text-[#0D2B5C]">{t.quickActions}</h2>
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
          <button
            onClick={() => onNavigate('pos')}
            className="flex items-center justify-center gap-2 rounded-xl bg-[#1565C0] px-4 py-3 text-sm font-bold text-white shadow-sm hover:bg-[#0D2B5C]"
          >
            <ShoppingBag className="h-4 w-4" />
            {t.newSale}
          </button>
          <button
            onClick={() => onNavigate('products')}
            className="flex items-center justify-center gap-2 rounded-xl border border-[#1565C0]/30 bg-[#DCE8FF]/60 px-4 py-3 text-sm font-bold text-[#0D2B5C] hover:bg-[#DCE8FF]"
          >
            <PackagePlus className="h-4 w-4" />
            {t.addProduct}
          </button>
          <button
            onClick={() => onNavigate('expenses')}
            className="flex items-center justify-center gap-2 rounded-xl border border-red-200 bg-[#FDE8E8]/60 px-4 py-3 text-sm font-bold text-[#E02424] hover:bg-[#FDE8E8]"
          >
            <Receipt className="h-4 w-4" />
            {t.addExpense}
          </button>
          <button
            onClick={() => onNavigate('accounts')}
            className="flex items-center justify-center gap-2 rounded-xl border border-amber-200 bg-[#FEF3C7]/70 px-4 py-3 text-sm font-bold text-[#D97706] hover:bg-[#FEF3C7]"
          >
            <ArrowUpRight className="h-4 w-4" />
            {t.collectDue}
          </button>
        </div>
      </div>

      {/* 7-day chart + Low Stock / Recent Sales */}
      <div className="grid grid-cols-1 gap-5 lg:grid-cols-3">
        <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm lg:col-span-2">
          <div className="mb-4 flex items-center justify-between">
            <h2 className="text-sm font-bold text-[#0D2B5C]">{t.salesVsExpense7d}</h2>
            <div className="flex items-center gap-4 text-xs">
              <span className="flex items-center gap-1.5">
                <span className="h-2.5 w-2.5 rounded-full bg-[#1565C0]" />
                {t.totalSales}
              </span>
              <span className="flex items-center gap-1.5">
                <span className="h-2.5 w-2.5 rounded-full bg-[#E02424]" />
                {t.totalExpenses}
              </span>
            </div>
          </div>

          <div className="grid h-48 grid-cols-7 items-end gap-2 border-b border-gray-200 pb-2 pt-4">
            {days.map((d) => {
              const sHeight = Math.max(4, Math.round((d.salesTotal / chartMax) * 140));
              const eHeight = Math.max(4, Math.round((d.expenseTotal / chartMax) * 140));
              return (
                <div key={d.label} className="flex flex-col items-center gap-2">
                  <div className="flex items-end gap-1">
                    <div
                      title={`${t.totalSales}: ${formatBdt(d.salesTotal)}`}
                      style={{ height: `${sHeight}px` }}
                      className="w-3.5 rounded-t-md bg-[#1565C0] transition-all sm:w-5"
                    />
                    <div
                      title={`${t.totalExpenses}: ${formatBdt(d.expenseTotal)}`}
                      style={{ height: `${eHeight}px` }}
                      className="w-3.5 rounded-t-md bg-[#E02424]/80 transition-all sm:w-5"
                    />
                  </div>
                  <span className="text-[11px] font-medium text-gray-500">{d.label}</span>
                </div>
              );
            })}
          </div>
        </div>

        <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm">
          <h2 className="mb-3 text-sm font-bold text-[#0D2B5C]">{t.lowStockProducts}</h2>
          {lowStockProducts.length === 0 ? (
            <p className="rounded-xl bg-emerald-50 p-4 text-xs text-emerald-800">{t.noLowStock}</p>
          ) : (
            <div className="space-y-2.5 max-h-52 overflow-y-auto pr-1">
              {lowStockProducts.slice(0, 8).map((p) => (
                <div
                  key={p.uuid}
                  className="flex items-center justify-between rounded-xl border border-red-100 bg-red-50/50 px-3 py-2"
                >
                  <div className="min-w-0">
                    <p className="truncate text-xs font-bold text-gray-900">{p.name}</p>
                    <p className="text-[11px] text-gray-500">{p.category || p.sku}</p>
                  </div>
                  <span className="ml-2 shrink-0 rounded-lg bg-[#E02424] px-2 py-0.5 font-mono-num text-xs font-bold text-white">
                    {p.currentStock}
                  </span>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>

      {/* Recent Sales */}
      <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm">
        <div className="mb-3 flex items-center justify-between">
          <h2 className="text-sm font-bold text-[#0D2B5C]">{t.recentSales}</h2>
          <button
            onClick={() => onNavigate('pos')}
            className="text-xs font-bold text-[#1565C0] hover:underline"
          >
            {t.newSale} →
          </button>
        </div>
        {state.sales.length === 0 ? (
          <p className="text-xs text-gray-500">{t.noSalesYet}</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead>
                <tr className="border-b border-gray-200 text-gray-500">
                  <th className="py-2 pr-3">{t.invoice}</th>
                  <th className="py-2 pr-3">{t.customer}</th>
                  <th className="py-2 pr-3">{t.paymentMethod}</th>
                  <th className="py-2 pr-3 text-right">{t.amount}</th>
                  <th className="py-2 text-right">{t.dueAmount}</th>
                </tr>
              </thead>
              <tbody>
                {state.sales.slice(0, 6).map((s) => (
                  <tr key={s.uuid} className="border-b border-gray-100">
                    <td className="py-2.5 pr-3">
                      <p className="font-mono-num font-bold text-[#0D2B5C]">{s.invoiceNumber}</p>
                      <p className="text-[11px] text-gray-400">
                        {formatDateTime(s.saleDate, state.settings.language)}
                      </p>
                    </td>
                    <td className="py-2.5 pr-3 font-medium text-gray-800">{s.customerName}</td>
                    <td className="py-2.5 pr-3 text-gray-600">{s.customPaymentMethod || s.paymentMethod}</td>
                    <td className="py-2.5 pr-3 text-right font-mono-num font-bold text-gray-900">
                      {formatBdt(s.grandTotal)}
                    </td>
                    <td className="py-2.5 text-right font-mono-num font-semibold text-[#D97706]">
                      {s.dueAmount > 0 ? formatBdt(s.dueAmount) : '—'}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}
