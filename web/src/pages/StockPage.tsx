import { useEffect, useMemo, useState } from 'react';
import { AlertTriangle, ArrowDownLeft, ArrowUpRight, Boxes } from 'lucide-react';
import { formatDateTime, type WebStrings } from '../i18n/strings';
import type { ShopAccount, ShopState, StockMovement } from '../types';
import { evaluateInventoryAlerts } from '../utils/inventoryAlerts';
import { hasPermission } from '../utils/rolePermissions';

interface Props {
  state: ShopState;
  currentAccount: ShopAccount | null;
  t: WebStrings;
  focusProductUuid?: string;
  initialLowStockOnly?: boolean;
  onConsumedFocus?: () => void;
  onAdjustStock: (
    productUuid: string,
    movementType: StockMovement['movementType'],
    deltaInput: number,
    notes: string
  ) => void;
}

export function StockPage({
  state,
  currentAccount,
  t,
  focusProductUuid,
  initialLowStockOnly = false,
  onConsumedFocus,
  onAdjustStock,
}: Props) {
  const canManageStock = hasPermission(currentAccount, 'MANAGE_STOCK');
  const activeProducts = useMemo(
    () => state.products.filter((p) => p.status === 'ACTIVE'),
    [state.products]
  );
  const alertSummary = useMemo(
    () => evaluateInventoryAlerts(state.products, state.settings),
    [state.products, state.settings]
  );

  const [selectedUuid, setSelectedUuid] = useState(
    focusProductUuid || activeProducts[0]?.uuid || ''
  );
  const [movementType, setMovementType] = useState<StockMovement['movementType']>('STOCK_IN');
  const [qty, setQty] = useState('1');
  const [notes, setNotes] = useState('');
  const [showLowStockOnly, setShowLowStockOnly] = useState(initialLowStockOnly);

  useEffect(() => {
    if (focusProductUuid || initialLowStockOnly) {
      if (focusProductUuid) {
        setSelectedUuid(focusProductUuid);
        setMovementType('STOCK_IN');
      }
      if (initialLowStockOnly) {
        setShowLowStockOnly(true);
      }
      onConsumedFocus?.();
    }
  }, [focusProductUuid, initialLowStockOnly, onConsumedFocus]);

  useEffect(() => {
    if (activeProducts.length === 0) {
      if (selectedUuid !== '') setSelectedUuid('');
      return;
    }
    if (!selectedUuid || !activeProducts.some((p) => p.uuid === selectedUuid)) {
      setSelectedUuid(activeProducts[0].uuid);
    }
  }, [activeProducts, selectedUuid]);

  function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    const targetUuid = selectedUuid || activeProducts[0]?.uuid;
    const count = Number(qty) || 0;
    if (!targetUuid || count === 0) return;
    onAdjustStock(targetUuid, movementType, count, notes);
    setQty('1');
    setNotes('');
  }

  return (
    <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
      {canManageStock && (
        <form
          onSubmit={handleSubmit}
          className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm lg:col-span-4 space-y-3 text-xs h-fit"
        >
          <div className="flex items-center gap-2 border-b border-gray-100 pb-3">
            <Boxes className="h-5 w-5 text-[#1565C0]" />
            <h2 className="text-sm font-extrabold text-[#0D2B5C]">{t.navStock}</h2>
          </div>

          <div>
            <label className="mb-1 block font-semibold text-gray-700">Product</label>
            <select
              value={selectedUuid || activeProducts[0]?.uuid || ''}
              onChange={(e) => setSelectedUuid(e.target.value)}
              className="w-full rounded-xl border border-gray-300 px-3 py-2"
            >
              {activeProducts.map((p) => (
                <option key={p.uuid} value={p.uuid}>
                  {p.name} ({p.currentStock})
                </option>
              ))}
            </select>
          </div>

          <div>
            <label className="mb-1 block font-semibold text-gray-700">Action</label>
            <select
              value={movementType}
              onChange={(e) => setMovementType(e.target.value as StockMovement['movementType'])}
              className="w-full rounded-xl border border-gray-300 px-3 py-2"
            >
              <option value="STOCK_IN">{t.stockIn} (+)</option>
              <option value="PURCHASE">Purchase (+)</option>
              <option value="RETURN">Return (+)</option>
              <option value="STOCK_OUT">{t.stockOut} (-)</option>
              <option value="DAMAGED">{t.damaged} (-)</option>
              <option value="ADJUSTMENT">{t.adjustment} (+/-)</option>
            </select>
          </div>

          <div>
            <label className="mb-1 block font-semibold text-gray-700">Quantity</label>
            <input
              type="number"
              value={qty}
              onChange={(e) => setQty(e.target.value)}
              className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
            />
          </div>

          <div>
            <label className="mb-1 block font-semibold text-gray-700">{t.notes}</label>
            <input
              type="text"
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              className="w-full rounded-xl border border-gray-300 px-3 py-2"
            />
          </div>

          <button
            type="submit"
            disabled={activeProducts.length === 0}
            className="w-full rounded-xl bg-[#1565C0] py-2.5 font-bold text-white hover:bg-[#0D2B5C] disabled:opacity-40"
          >
            {t.save}
          </button>
        </form>
      )}

      <div className={`space-y-4 ${canManageStock ? 'lg:col-span-8' : 'lg:col-span-12'}`}>
        <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm">
          <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <AlertTriangle
                className={`h-4 w-4 ${
                  alertSummary.outOfStockCount > 0 ? 'text-[#E02424]' : 'text-[#D97706]'
                }`}
              />
              <h2 className="text-sm font-extrabold text-[#0D2B5C]">
                {t.lowStockProducts} ({alertSummary.items.length})
              </h2>
            </div>
            <button
              type="button"
              onClick={() => setShowLowStockOnly((v) => !v)}
              className={`rounded-xl px-3 py-1.5 text-xs font-bold transition ${
                showLowStockOnly
                  ? 'bg-[#D97706] text-white'
                  : 'border border-amber-200 bg-amber-50 text-[#D97706] hover:bg-amber-100'
              }`}
            >
              {showLowStockOnly ? t.close : t.inspectAllAlerts}
            </button>
          </div>

          {alertSummary.items.length === 0 ? (
            <p className="rounded-xl bg-emerald-50 p-3 text-xs font-semibold text-emerald-800">
              {t.noLowStock}
            </p>
          ) : (
            <div
              className={`grid grid-cols-1 gap-2 sm:grid-cols-2 ${
                showLowStockOnly ? 'max-h-72 overflow-y-auto pr-1' : ''
              }`}
            >
              {(showLowStockOnly ? alertSummary.items : alertSummary.items.slice(0, 4)).map(
                (item) => {
                  const isSelected = selectedUuid === item.product.uuid;
                  return (
                    <button
                      type="button"
                      key={item.product.uuid}
                      onClick={() => {
                        setSelectedUuid(item.product.uuid);
                        setMovementType('STOCK_IN');
                      }}
                      className={`flex items-center justify-between rounded-xl border px-3 py-2.5 text-left text-xs transition ${
                        isSelected
                          ? 'border-[#1565C0] bg-blue-50/70 ring-1 ring-[#1565C0]'
                          : item.isOutOfStock
                          ? 'border-red-200 bg-red-50/60 hover:border-red-300'
                          : 'border-amber-200 bg-amber-50/60 hover:border-amber-300'
                      }`}
                    >
                      <div className="min-w-0 pr-2">
                        <p className="truncate font-bold text-[#0D2B5C]">{item.product.name}</p>
                        <p className="text-[11px] text-gray-500">
                          {t.stock}: {item.product.currentStock} / {t.minAlert}:{' '}
                          {item.effectiveThreshold}
                        </p>
                      </div>
                      <span
                        className={`shrink-0 rounded-lg px-2 py-0.5 font-mono-num text-[11px] font-bold text-white ${
                          item.isOutOfStock ? 'bg-[#E02424]' : 'bg-[#D97706]'
                        }`}
                      >
                        {item.isOutOfStock ? t.outOfStockBadge : t.lowStockBadge}
                      </span>
                    </button>
                  );
                }
              )}
            </div>
          )}
        </div>

        <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm">
          <h2 className="mb-3 text-sm font-extrabold text-[#0D2B5C]">{t.movementHistory}</h2>
          <div className="space-y-2 max-h-[420px] overflow-y-auto pr-1">
            {state.stockMovements.slice(0, 80).map((m) => (
              <div
                key={m.uuid}
                className="flex items-center justify-between rounded-xl border border-gray-100 bg-gray-50/70 px-3.5 py-2.5 text-xs"
              >
                <div className="flex items-center gap-2.5">
                  <span
                    className={`rounded-lg p-1.5 ${
                      m.quantityDelta >= 0
                        ? 'bg-emerald-100 text-emerald-700'
                        : 'bg-red-100 text-red-700'
                    }`}
                  >
                    {m.quantityDelta >= 0 ? (
                      <ArrowDownLeft className="h-4 w-4" />
                    ) : (
                      <ArrowUpRight className="h-4 w-4" />
                    )}
                  </span>
                  <div>
                    <p className="font-bold text-gray-900">{m.productName}</p>
                    <p className="text-[11px] text-gray-500">
                      {m.movementType} • {formatDateTime(m.createdAt, state.settings.language)}
                      {m.notes ? ` • ${m.notes}` : ''}
                    </p>
                  </div>
                </div>
                <div className="text-right font-mono-num">
                  <p
                    className={`font-extrabold ${
                      m.quantityDelta >= 0 ? 'text-emerald-700' : 'text-red-700'
                    }`}
                  >
                    {m.quantityDelta >= 0 ? `+${m.quantityDelta}` : m.quantityDelta}
                  </p>
                  <p className="text-[11px] text-gray-500">
                    {m.stockBefore} → {m.stockAfter}
                  </p>
                </div>
              </div>
            ))}
            {state.stockMovements.length === 0 && (
              <p className="py-8 text-center text-xs text-gray-500">No stock movements recorded yet.</p>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
