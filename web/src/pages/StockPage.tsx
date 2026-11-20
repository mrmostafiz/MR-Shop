import { useState } from 'react';
import { ArrowDownLeft, ArrowUpRight, Boxes } from 'lucide-react';
import { formatDateTime, type WebStrings } from '../i18n/strings';
import type { ShopState, StockMovement } from '../types';

interface Props {
  state: ShopState;
  t: WebStrings;
  onAdjustStock: (
    productUuid: string,
    movementType: StockMovement['movementType'],
    deltaInput: number,
    notes: string
  ) => void;
}

export function StockPage({ state, t, onAdjustStock }: Props) {
  const [selectedUuid, setSelectedUuid] = useState(state.products[0]?.uuid ?? '');
  const [movementType, setMovementType] = useState<StockMovement['movementType']>('STOCK_IN');
  const [qty, setQty] = useState('1');
  const [notes, setNotes] = useState('');

  function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    const targetUuid = selectedUuid || state.products[0]?.uuid;
    const count = Number(qty) || 0;
    if (!targetUuid || count === 0) return;
    onAdjustStock(targetUuid, movementType, count, notes);
    setQty('1');
    setNotes('');
  }

  return (
    <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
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
            value={selectedUuid || state.products[0]?.uuid || ''}
            onChange={(e) => setSelectedUuid(e.target.value)}
            className="w-full rounded-xl border border-gray-300 px-3 py-2"
          >
            {state.products.map((p) => (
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
          disabled={state.products.length === 0}
          className="w-full rounded-xl bg-[#1565C0] py-2.5 font-bold text-white hover:bg-[#0D2B5C] disabled:opacity-40"
        >
          {t.save}
        </button>
      </form>

      <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm lg:col-span-8">
        <h2 className="mb-3 text-sm font-extrabold text-[#0D2B5C]">{t.movementHistory}</h2>
        <div className="space-y-2 max-h-[540px] overflow-y-auto pr-1">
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
  );
}
