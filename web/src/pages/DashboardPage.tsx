import { useMemo, useState } from 'react';
import {
  AlertTriangle,
  ArrowUpRight,
  Bell,
  BookText,
  PackagePlus,
  Receipt,
  ShoppingBag,
  SlidersHorizontal,
  Sparkles,
  TrendingUp,
  Wallet,
  X,
} from 'lucide-react';
import { formatBdt, formatDateTime, localizeInvoiceCustomerName, localizePaymentMethod, type WebStrings } from '../i18n/strings';
import type { NavTab, ShopAccount, ShopState } from '../types';
import { evaluateInventoryAlerts } from '../utils/inventoryAlerts';
import { hasPermission } from '../utils/rolePermissions';

interface Props {
  state: ShopState;
  currentAccount: ShopAccount | null;
  t: WebStrings;
  onNavigate: (tab: NavTab, focusProductUuid?: string, showLowStock?: boolean) => void;
  onOpenAi: () => void;
  onDismissLowStockBanner: (signature: string) => void;
  onUpdateThresholdSettings: (params: {
    defaultThreshold: number;
    useGlobalThreshold: boolean;
    notifyLowStock: boolean;
    applyToAllProducts: boolean;
  }) => void;
}

export function DashboardPage({
  state,
  currentAccount,
  t,
  onNavigate,
  onOpenAi,
  onDismissLowStockBanner,
  onUpdateThresholdSettings,
}: Props) {
  const canViewProfit = hasPermission(currentAccount, 'VIEW_PROFIT');
  const canManageStock = hasPermission(currentAccount, 'MANAGE_STOCK');
  const canManageProducts = hasPermission(currentAccount, 'MANAGE_PRODUCTS');
  const canManageExpenses = hasPermission(currentAccount, 'MANAGE_EXPENSES');
  const canManagePayments = hasPermission(currentAccount, 'MANAGE_PAYMENTS');
  const [inspectModalOpen, setInspectModalOpen] = useState(false);
  const [thresholdModalOpen, setThresholdModalOpen] = useState(false);

  const [thresholdInput, setThresholdInput] = useState(
    String(Math.max(1, state.settings.defaultMinStockThreshold || 5))
  );
  const [useGlobalInput, setUseGlobalInput] = useState(
    Boolean(state.settings.useGlobalMinStockThreshold)
  );
  const [notifyInput, setNotifyInput] = useState(state.settings.notifyLowStock !== false);
  const [applyAllInput, setApplyAllInput] = useState(false);

  function openThresholdModal() {
    setThresholdInput(String(Math.max(1, state.settings.defaultMinStockThreshold || 5)));
    setUseGlobalInput(Boolean(state.settings.useGlobalMinStockThreshold));
    setNotifyInput(state.settings.notifyLowStock !== false);
    setApplyAllInput(false);
    setThresholdModalOpen(true);
  }

  function handleSaveThreshold(e: React.FormEvent) {
    e.preventDefault();
    const parsed = Math.max(1, Math.min(9999, Math.trunc(Number(thresholdInput) || 5)));
    onUpdateThresholdSettings({
      defaultThreshold: parsed,
      useGlobalThreshold: useGlobalInput,
      notifyLowStock: notifyInput,
      applyToAllProducts: applyAllInput,
    });
    setThresholdModalOpen(false);
  }

  const alertSummary = useMemo(
    () => evaluateInventoryAlerts(state.products, state.settings),
    [state.products, state.settings]
  );

  const { todaySales, netProfit, totalDue, cashBalance, days, chartMax } = useMemo(() => {
    const startOfToday = new Date();
    startOfToday.setHours(0, 0, 0, 0);
    const todayMs = startOfToday.getTime();
    const weekStartMs = todayMs - 6 * 86400_000;
    const tomorrowMs = todayMs + 86400_000;

    let tSales = 0;
    let tGrossProfit = 0;
    let tExpenses = 0;
    const daySalesBucket = new Float64Array(7);
    const dayExpenseBucket = new Float64Array(7);

    for (let i = 0; i < state.sales.length; i++) {
      const s = state.sales[i];
      if (s.saleDate >= todayMs) {
        tSales += s.grandTotal;
        tGrossProfit += s.grossProfit;
      }
      if (s.saleDate >= weekStartMs && s.saleDate < tomorrowMs) {
        const idx = Math.floor((s.saleDate - weekStartMs) / 86400_000);
        if (idx >= 0 && idx < 7) daySalesBucket[idx] += s.grandTotal;
      }
    }

    for (let i = 0; i < state.expenses.length; i++) {
      const e = state.expenses[i];
      if (e.expenseDate >= todayMs) {
        tExpenses += e.amount;
      }
      if (e.expenseDate >= weekStartMs && e.expenseDate < tomorrowMs) {
        const idx = Math.floor((e.expenseDate - weekStartMs) / 86400_000);
        if (idx >= 0 && idx < 7) dayExpenseBucket[idx] += e.amount;
      }
    }

    let dueSum = 0;
    for (let i = 0; i < state.customers.length; i++) {
      const d = state.customers[i].totalDue;
      if (d > 0) dueSum += d;
    }
    const cashBal = state.cashBook.length > 0 ? state.cashBook[0].balanceAfter : 0;

    let maxVal = 1;
    const chartDays = Array.from({ length: 7 }, (_, idx) => {
      const start = weekStartMs + idx * 86400_000;
      const d = new Date(start);
      const salesTotal = daySalesBucket[idx];
      const expenseTotal = dayExpenseBucket[idx];
      if (salesTotal > maxVal) maxVal = salesTotal;
      if (expenseTotal > maxVal) maxVal = expenseTotal;
      return {
        dayMs: start,
        label: d.toLocaleDateString(state.settings.language === 'bn' ? 'bn-BD' : 'en-US', {
          weekday: 'short',
        }),
        salesTotal,
        expenseTotal,
      };
    });

    return {
      todaySales: tSales,
      netProfit: tGrossProfit - tExpenses,
      totalDue: dueSum,
      cashBalance: cashBal,
      days: chartDays,
      chartMax: maxVal,
    };
  }, [state.sales, state.expenses, state.customers, state.cashBook, state.settings.language]);

  const isCritical = alertSummary.outOfStockCount > 0;

  return (
    <div className="space-y-5">
      {/* Inventory Threshold Notification Banner */}
      {alertSummary.isBannerVisible && (
        <div
          className={`rounded-2xl border p-4 shadow-sm transition ${
            isCritical
              ? 'border-red-300 bg-[#FDE8E8]'
              : 'border-amber-300 bg-[#FEF3C7]'
          }`}
        >
          <div className="flex items-start justify-between gap-3">
            <div className="flex items-start gap-3">
              <span
                className={`mt-0.5 rounded-xl p-2 text-white shadow-sm ${
                  isCritical ? 'bg-[#E02424]' : 'bg-[#D97706]'
                }`}
              >
                <AlertTriangle className="h-5 w-5" />
              </span>
              <div>
                <h2 className="text-sm font-extrabold text-[#0D2B5C]">
                  {isCritical ? t.inventoryCriticalTitle : t.inventoryWarningTitle} (
                  {alertSummary.items.length})
                </h2>
                <p className="mt-0.5 text-xs text-[#0D2B5C]/80">{t.inventoryWarningSummary}</p>
                <div className="mt-2 flex flex-wrap items-center gap-1.5 text-[11px] font-bold">
                  {alertSummary.outOfStockCount > 0 && (
                    <span className="rounded-full bg-white px-2.5 py-0.5 text-[#E02424]">
                      {t.outOfStockBadge}: {alertSummary.outOfStockCount}
                    </span>
                  )}
                  {alertSummary.lowStockOnlyCount > 0 && (
                    <span className="rounded-full bg-white px-2.5 py-0.5 text-[#D97706]">
                      {t.lowStockBadge}: {alertSummary.lowStockOnlyCount}
                    </span>
                  )}
                  {state.settings.useGlobalMinStockThreshold && (
                    <span className="rounded-full bg-white px-2.5 py-0.5 text-[#1565C0]">
                      {t.defaultMinThresholdLabel}: ≤ {state.settings.defaultMinStockThreshold}
                    </span>
                  )}
                </div>
              </div>
            </div>
            <button
              onClick={() => onDismissLowStockBanner(alertSummary.signature)}
              aria-label={t.dismissWarning}
              className="rounded-lg p-1.5 text-[#0D2B5C]/70 hover:bg-white/60"
            >
              <X className="h-4 w-4" />
            </button>
          </div>

          <div className="mt-3 grid grid-cols-1 gap-2 rounded-xl bg-white/85 p-2.5 sm:grid-cols-3">
            {alertSummary.items.slice(0, 3).map((item) => (
              <button
                key={item.product.uuid}
                onClick={() => onNavigate('stock', item.product.uuid, true)}
                className="flex items-center justify-between rounded-lg border border-gray-100 bg-white px-3 py-2 text-left hover:border-[#1565C0]/40"
              >
                <div className="min-w-0 pr-2">
                  <p className="truncate text-xs font-bold text-gray-900">{item.product.name}</p>
                  <p className="text-[11px] text-gray-500">
                    {t.minAlert}: {item.effectiveThreshold}
                  </p>
                </div>
                <span
                  className={`shrink-0 rounded-md px-2 py-0.5 font-mono-num text-xs font-extrabold ${
                    item.isOutOfStock
                      ? 'bg-[#FDE8E8] text-[#E02424]'
                      : 'bg-[#FEF3C7] text-[#D97706]'
                  }`}
                >
                  {item.product.currentStock}/{item.effectiveThreshold}
                </span>
              </button>
            ))}
          </div>

          <div className="mt-3 flex flex-wrap items-center gap-2">
            <button
              onClick={() => setInspectModalOpen(true)}
              className={`rounded-xl px-3.5 py-2 text-xs font-bold text-white shadow-sm ${
                isCritical ? 'bg-[#E02424] hover:bg-red-700' : 'bg-[#D97706] hover:bg-amber-700'
              }`}
            >
              {t.inspectAllAlerts} ({alertSummary.items.length})
            </button>
            <button
              onClick={() => onNavigate('stock', undefined, true)}
              className="rounded-xl border border-[#0D2B5C]/25 bg-white px-3.5 py-2 text-xs font-bold text-[#0D2B5C] hover:bg-gray-50"
            >
              {t.restockAction}
            </button>
            {canManageStock && (
              <button
                onClick={openThresholdModal}
                className="inline-flex items-center gap-1.5 rounded-xl border border-[#1565C0]/30 bg-white px-3.5 py-2 text-xs font-bold text-[#1565C0] hover:bg-blue-50"
              >
                <SlidersHorizontal className="h-3.5 w-3.5" />
                {t.configureThreshold}
              </button>
            )}
          </div>
        </div>
      )}

      {/* KPI Cards */}
      <div
        className={`grid grid-cols-1 gap-4 sm:grid-cols-2 ${
          canViewProfit ? 'xl:grid-cols-4' : 'xl:grid-cols-3'
        }`}
      >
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

        {canViewProfit && (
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
        )}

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
            {canManageStock ? (
              <button
                onClick={openThresholdModal}
                title={t.configureThreshold}
                className="rounded-xl bg-[#FDE8E8] p-2 text-[#E02424] hover:bg-red-200/70"
              >
                <AlertTriangle className="h-4 w-4" />
              </button>
            ) : (
              <span className="rounded-xl bg-[#FDE8E8] p-2 text-[#E02424]">
                <AlertTriangle className="h-4 w-4" />
              </span>
            )}
          </div>
          <div className="mt-2 flex items-baseline justify-between">
            <p className="font-mono-num text-2xl font-extrabold text-[#E02424]">
              {alertSummary.items.length}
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
        <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-6">
          <button
            onClick={() => onNavigate('pos')}
            className="flex items-center justify-center gap-2 rounded-xl bg-[#1565C0] px-4 py-3 text-sm font-bold text-white shadow-sm hover:bg-[#0D2B5C]"
          >
            <ShoppingBag className="h-4 w-4" />
            {t.newSale}
          </button>
          <button
            onClick={onOpenAi}
            className="flex items-center justify-center gap-2 rounded-xl border border-indigo-200 bg-[#0D2B5C] px-4 py-3 text-sm font-bold text-[#FFC400] shadow-sm hover:bg-[#1565C0]"
          >
            <Sparkles className="h-4 w-4" />
            {t.aiAssistantTitle}
          </button>
          <button
            onClick={() => onNavigate('tally')}
            className="flex items-center justify-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50/70 px-4 py-3 text-sm font-bold text-[#059669] hover:bg-emerald-100/70"
          >
            <BookText className="h-4 w-4" />
            {t.navTallyKhata}
          </button>
          {canManageProducts && (
            <button
              onClick={() => onNavigate('products')}
              className="flex items-center justify-center gap-2 rounded-xl border border-[#1565C0]/30 bg-[#DCE8FF]/60 px-4 py-3 text-sm font-bold text-[#0D2B5C] hover:bg-[#DCE8FF]"
            >
              <PackagePlus className="h-4 w-4" />
              {t.addProduct}
            </button>
          )}
          {canManageExpenses && (
            <button
              onClick={() => onNavigate('expenses')}
              className="flex items-center justify-center gap-2 rounded-xl border border-red-200 bg-[#FDE8E8]/60 px-4 py-3 text-sm font-bold text-[#E02424] hover:bg-[#FDE8E8]"
            >
              <Receipt className="h-4 w-4" />
              {t.addExpense}
            </button>
          )}
          {canManagePayments && (
            <button
              onClick={() => onNavigate('accounts')}
              className="flex items-center justify-center gap-2 rounded-xl border border-amber-200 bg-[#FEF3C7]/70 px-4 py-3 text-sm font-bold text-[#D97706] hover:bg-[#FEF3C7]"
            >
              <ArrowUpRight className="h-4 w-4" />
              {t.collectDue}
            </button>
          )}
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
                <div key={d.dayMs} className="flex flex-col items-center gap-2">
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
          <div className="mb-3 flex items-center justify-between gap-2">
            <h2 className="text-sm font-bold text-[#0D2B5C]">{t.lowStockProducts}</h2>
            {canManageStock && (
              <button
                onClick={openThresholdModal}
                className="inline-flex items-center gap-1 rounded-lg bg-blue-50 px-2.5 py-1 text-[11px] font-bold text-[#1565C0] hover:bg-blue-100"
              >
                <SlidersHorizontal className="h-3 w-3" />
                {t.configureThreshold}
              </button>
            )}
          </div>
          {alertSummary.items.length === 0 ? (
            <p className="rounded-xl bg-emerald-50 p-4 text-xs text-emerald-800">{t.noLowStock}</p>
          ) : (
            <div className="space-y-2.5 max-h-56 overflow-y-auto pr-1">
              {alertSummary.items.slice(0, 8).map((item) => {
                const ratio =
                  item.effectiveThreshold > 0
                    ? Math.max(0, Math.min(100, (item.product.currentStock / item.effectiveThreshold) * 100))
                    : 0;
                return (
                  <button
                    key={item.product.uuid}
                    onClick={() => onNavigate('stock', item.product.uuid, true)}
                    className={`w-full rounded-xl border px-3 py-2 text-left transition hover:shadow-sm ${
                      item.isOutOfStock
                        ? 'border-red-200 bg-red-50/70'
                        : 'border-amber-200 bg-amber-50/60'
                    }`}
                  >
                    <div className="flex items-center justify-between">
                      <div className="min-w-0 pr-2">
                        <p className="truncate text-xs font-bold text-gray-900">{item.product.name}</p>
                        <p className="text-[11px] text-gray-500">
                          {t.minAlert}: {item.effectiveThreshold} • {item.product.category || item.product.sku}
                        </p>
                      </div>
                      <span
                        className={`ml-2 shrink-0 rounded-lg px-2 py-0.5 font-mono-num text-xs font-bold text-white ${
                          item.isOutOfStock ? 'bg-[#E02424]' : 'bg-[#D97706]'
                        }`}
                      >
                        {item.product.currentStock}/{item.effectiveThreshold}
                      </span>
                    </div>
                    <div className="mt-1.5 h-1.5 w-full overflow-hidden rounded-full bg-white">
                      <div
                        style={{ width: `${ratio}%` }}
                        className={`h-full rounded-full ${
                          item.isOutOfStock ? 'bg-[#E02424]' : 'bg-[#D97706]'
                        }`}
                      />
                    </div>
                  </button>
                );
              })}
              {alertSummary.items.length > 8 && (
                <button
                  onClick={() => setInspectModalOpen(true)}
                  className="w-full py-1 text-center text-xs font-bold text-[#1565C0] hover:underline"
                >
                  {t.inspectAllAlerts} ({alertSummary.items.length})
                </button>
              )}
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
                    <td className="py-2.5 pr-3 font-medium text-gray-800">
                      {localizeInvoiceCustomerName(s.customerName, state.settings.language)}
                    </td>
                    <td className="py-2.5 pr-3 text-gray-600">
                      {localizePaymentMethod(s.paymentMethod, s.customPaymentMethod, state.settings.language)}
                    </td>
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

      {/* Inspect All Low-Stock Alerts Modal */}
      {inspectModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
          <div className="max-h-[85vh] w-full max-w-lg overflow-hidden rounded-2xl bg-white shadow-2xl flex flex-col">
            <div className="flex items-center justify-between border-b border-gray-100 px-5 py-4">
              <div className="flex items-center gap-2">
                <Bell className="h-5 w-5 text-[#E02424]" />
                <h3 className="text-sm font-extrabold text-[#0D2B5C]">
                  {t.activeThresholdAlertsHeader} ({alertSummary.items.length})
                </h3>
              </div>
              <button
                onClick={() => setInspectModalOpen(false)}
                className="rounded-full p-1 text-gray-500 hover:bg-gray-100"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
            <div className="flex-1 space-y-2.5 overflow-y-auto p-5">
              {alertSummary.items.length === 0 ? (
                <p className="rounded-xl bg-emerald-50 p-4 text-xs text-emerald-800">{t.noLowStock}</p>
              ) : (
                alertSummary.items.map((item) => (
                  <div
                    key={item.product.uuid}
                    className="flex items-center justify-between rounded-xl border border-gray-200 p-3 text-xs"
                  >
                    <div className="min-w-0 pr-2">
                      <p className="truncate font-bold text-[#0D2B5C]">{item.product.name}</p>
                      <p className="text-[11px] text-gray-500">
                        {t.stock}: {item.product.currentStock} / {t.minAlert}: {item.effectiveThreshold}
                      </p>
                    </div>
                    <button
                      onClick={() => {
                        setInspectModalOpen(false);
                        onNavigate('stock', item.product.uuid, true);
                      }}
                      className="shrink-0 rounded-lg bg-[#1565C0] px-3 py-1.5 font-bold text-white hover:bg-[#0D2B5C]"
                    >
                      {t.restockAction}
                    </button>
                  </div>
                ))
              )}
            </div>
            <div className="flex items-center justify-between border-t border-gray-100 px-5 py-3 text-xs">
              {canManageStock ? (
                <button
                  onClick={() => {
                    setInspectModalOpen(false);
                    openThresholdModal();
                  }}
                  className="font-bold text-[#1565C0] hover:underline"
                >
                  {t.configureThreshold}
                </button>
              ) : (
                <span />
              )}
              <button
                onClick={() => setInspectModalOpen(false)}
                className="rounded-xl border border-gray-300 px-4 py-1.5 font-bold text-gray-700"
              >
                {t.close}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Threshold Settings Modal */}
      {thresholdModalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
          <form
            onSubmit={handleSaveThreshold}
            className="w-full max-w-md rounded-2xl bg-white p-5 shadow-2xl space-y-4 text-xs"
          >
            <div className="flex items-center justify-between border-b border-gray-100 pb-3">
              <div className="flex items-center gap-2">
                <SlidersHorizontal className="h-4 w-4 text-[#1565C0]" />
                <h3 className="text-sm font-extrabold text-[#0D2B5C]">{t.thresholdSettingsTitle}</h3>
              </div>
              <button
                type="button"
                onClick={() => setThresholdModalOpen(false)}
                className="rounded-full p-1 text-gray-500 hover:bg-gray-100"
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            <p className="text-gray-600">{t.thresholdRuleHint}</p>

            <div>
              <label className="mb-1 block font-bold text-gray-700">
                {t.defaultMinThresholdLabel}
              </label>
              <input
                type="number"
                min={1}
                max={9999}
                value={thresholdInput}
                onChange={(e) => setThresholdInput(e.target.value)}
                className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num text-sm focus:border-[#1565C0] focus:outline-none"
              />
            </div>

            <label className="flex items-center justify-between gap-2 rounded-xl border border-gray-200 p-3 cursor-pointer">
              <span className="font-semibold text-gray-800">{t.useGlobalThresholdLabel}</span>
              <input
                type="checkbox"
                checked={useGlobalInput}
                onChange={(e) => setUseGlobalInput(e.target.checked)}
                className="h-4 w-4 accent-[#1565C0]"
              />
            </label>

            <label className="flex items-center justify-between gap-2 rounded-xl border border-gray-200 p-3 cursor-pointer">
              <span className="font-semibold text-gray-800">{t.enableDashboardStockAlerts}</span>
              <input
                type="checkbox"
                checked={notifyInput}
                onChange={(e) => setNotifyInput(e.target.checked)}
                className="h-4 w-4 accent-[#1565C0]"
              />
            </label>

            <label className="flex items-center gap-2 rounded-xl border border-blue-100 bg-blue-50/50 p-3 cursor-pointer">
              <input
                type="checkbox"
                checked={applyAllInput}
                onChange={(e) => setApplyAllInput(e.target.checked)}
                className="h-4 w-4 accent-[#1565C0]"
              />
              <span className="font-semibold text-[#0D2B5C]">{t.applyThresholdToAllLabel}</span>
            </label>

            <div className="flex justify-end gap-2 pt-1">
              <button
                type="button"
                onClick={() => setThresholdModalOpen(false)}
                className="rounded-xl border border-gray-300 px-4 py-2 font-bold text-gray-700"
              >
                {t.cancel}
              </button>
              <button
                type="submit"
                className="rounded-xl bg-[#1565C0] px-5 py-2 font-bold text-white hover:bg-[#0D2B5C]"
              >
                {t.save}
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}

