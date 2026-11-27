import { useMemo, useState } from 'react';
import { Camera, Minus, Plus, Printer, Search, ShoppingCart, Trash2 } from 'lucide-react';
import { BarcodeScannerModal } from '../components/BarcodeScannerModal';
import { InvoiceModal } from '../components/InvoiceModal';
import { formatBdt, formatDateTime, type WebStrings } from '../i18n/strings';
import type { Product, Sale, ShopState } from '../types';
import { isProductBelowThreshold } from '../utils/inventoryAlerts';

interface Props {
  state: ShopState;
  t: WebStrings;
  onCompleteSale: (params: {
    cart: Array<{ product: Product; quantity: number; unitPrice: number }>;
    customerUuid: string;
    discountAmount: number;
    paidAmount: number;
    paymentMethod: string;
    customPaymentMethod: string;
    notes: string;
  }) => Sale | null;
}

export function PosPage({ state, t, onCompleteSale }: Props) {
  const [search, setSearch] = useState('');
  const [wholesaleMode, setWholesaleMode] = useState(false);
  const [cart, setCart] = useState<Array<{ product: Product; quantity: number; unitPrice: number }>>([]);
  const [customerUuid, setCustomerUuid] = useState(state.customers[0]?.uuid ?? '');
  const [discountInput, setDiscountInput] = useState('0');
  const [paidInput, setPaidInput] = useState('');
  const [paymentMethod, setPaymentMethod] = useState('CASH');
  const [customMethod, setCustomMethod] = useState('');
  const [notes, setNotes] = useState('');
  const [scannerOpen, setScannerOpen] = useState(false);
  const [scanFeedback, setScanFeedback] = useState<{ ok: boolean; text: string } | null>(null);
  const [activeInvoice, setActiveInvoice] = useState<Sale | null>(null);

  const activeProducts = useMemo(() => {
    const q = search.trim().toLowerCase();
    return state.products.filter((p) => {
      if (p.status !== 'ACTIVE') return false;
      if (!q) return true;
      return (
        p.name.toLowerCase().includes(q) ||
        p.sku.toLowerCase().includes(q) ||
        p.barcode.toLowerCase().includes(q) ||
        p.brand.toLowerCase().includes(q)
      );
    });
  }, [state.products, search]);

  const effectiveCustomerUuid = useMemo(() => {
    if (customerUuid && state.customers.some((c) => c.uuid === customerUuid)) {
      return customerUuid;
    }
    return state.customers.find((c) => c.isDefault)?.uuid ?? state.customers[0]?.uuid ?? '';
  }, [customerUuid, state.customers]);

  const subtotal = cart.reduce((sum, item) => sum + item.unitPrice * item.quantity, 0);
  const discount = Math.max(0, Math.min(subtotal, Number(discountInput) || 0));
  const grandTotal = Math.max(0, subtotal - discount);
  const paidAmount = paidInput === '' ? grandTotal : Math.max(0, Math.min(grandTotal, Number(paidInput) || 0));
  const dueAmount = Math.max(0, grandTotal - paidAmount);

  function extractScanCandidates(rawCode: string): string[] {
    const trimmed = rawCode.trim();
    if (!trimmed) return [];
    const set = new Set<string>([trimmed]);
    if (trimmed.startsWith('{') && trimmed.endsWith('}')) {
      try {
        const parsed = JSON.parse(trimmed) as Record<string, unknown>;
        for (const key of ['barcode', 'sku', 'code', 'serial', 'serialOrImei', 'imei']) {
          const val = parsed[key];
          if (typeof val === 'string' && val.trim()) set.add(val.trim());
        }
      } catch {
        // not JSON
      }
    }
    for (const part of trimmed.split(/[\n;|,]/)) {
      const clean = part.trim();
      const idx = Math.min(
        clean.indexOf('=') > 0 ? clean.indexOf('=') : Infinity,
        clean.indexOf(':') > 0 ? clean.indexOf(':') : Infinity
      );
      if (Number.isFinite(idx)) {
        const value = clean.slice(idx + 1).trim();
        if (value) set.add(value);
      }
    }
    return Array.from(set);
  }

  function findProductForScan(rawCode: string): Product | undefined {
    const candidates = extractScanCandidates(rawCode).map((c) => c.toLowerCase());
    for (const candidate of candidates) {
      const match = state.products.find(
        (p) =>
          p.status === 'ACTIVE' &&
          ((p.barcode && p.barcode.trim().toLowerCase() === candidate) ||
            (p.sku && p.sku.trim().toLowerCase() === candidate) ||
            (p.serialOrImei && p.serialOrImei.trim().toLowerCase() === candidate))
      );
      if (match) return match;
    }
    return undefined;
  }

  function addToCartChecked(prod: Product): { ok: boolean; text: string } {
    if (prod.currentStock <= 0) {
      return { ok: false, text: `${t.outOfStockMsg}: ${prod.name}` };
    }
    const existing = cart.find((i) => i.product.uuid === prod.uuid);
    if (existing && existing.quantity >= prod.currentStock) {
      return { ok: false, text: `${t.stockLimitReachedMsg}: ${prod.name} (${prod.currentStock})` };
    }
    const nextQty = (existing?.quantity ?? 0) + 1;
    const price = wholesaleMode && prod.wholesalePrice > 0 ? prod.wholesalePrice : prod.sellingPrice;
    setCart((prev) => {
      const cur = prev.find((i) => i.product.uuid === prod.uuid);
      if (cur) {
        if (cur.quantity >= prod.currentStock) return prev;
        return prev.map((i) =>
          i.product.uuid === prod.uuid ? { ...i, quantity: i.quantity + 1 } : i
        );
      }
      return [...prev, { product: prod, quantity: 1, unitPrice: price }];
    });
    return { ok: true, text: `${t.addedToCartPrefix}: ${prod.name} (×${nextQty})` };
  }

  function addToCart(prod: Product) {
    addToCartChecked(prod);
  }

  function handleBarcodeMatch(code: string, keepOpen = false) {
    const match = findProductForScan(code);
    if (match) {
      const feedback = addToCartChecked(match);
      setScanFeedback(feedback);
      setSearch('');
    } else {
      setScanFeedback({ ok: false, text: `${t.productNotFoundMsg}: ${code}` });
      if (!keepOpen) {
        setSearch(code);
      }
    }
    if (!keepOpen) {
      setScannerOpen(false);
    }
  }

  function handleCheckout() {
    if (cart.length === 0) return;
    const sale = onCompleteSale({
      cart,
      customerUuid: effectiveCustomerUuid,
      discountAmount: discount,
      paidAmount,
      paymentMethod,
      customPaymentMethod: paymentMethod === 'CUSTOM' ? customMethod : '',
      notes,
    });
    if (sale) {
      setCart([]);
      setDiscountInput('0');
      setPaidInput('');
      setNotes('');
      setActiveInvoice(sale);
    }
  }

  return (
    <div className="space-y-5">
      <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
        {/* Product Grid */}
        <div className="space-y-4 lg:col-span-7">
          <div className="flex flex-wrap items-center gap-2 rounded-2xl border border-gray-200 bg-white p-3 shadow-sm">
            <div className="relative flex-1 min-w-[200px]">
              <Search className="absolute left-3 top-2.5 h-4 w-4 text-gray-400" />
              <input
                type="text"
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && search.trim()) {
                    const exact = findProductForScan(search);
                    if (exact) {
                      e.preventDefault();
                      addToCartChecked(exact);
                      setSearch('');
                    }
                  }
                }}
                placeholder={t.searchProductsOrBarcode}
                className="w-full rounded-xl border border-gray-200 bg-gray-50 py-2 pl-9 pr-3 text-sm focus:border-[#1565C0] focus:bg-white focus:outline-none"
              />
            </div>

            <button
              onClick={() => {
                setScanFeedback(null);
                setScannerOpen(true);
              }}
              className="flex items-center gap-1.5 rounded-xl bg-[#FFC400] px-3.5 py-2 text-xs font-bold text-[#0D2B5C] hover:bg-[#E5AE00]"
            >
              <Camera className="h-4 w-4" />
              {t.cameraScan}
            </button>

            <button
              onClick={() => setWholesaleMode((v) => !v)}
              className={`rounded-xl px-3.5 py-2 text-xs font-bold border ${
                wholesaleMode
                  ? 'border-[#1565C0] bg-[#1565C0] text-white'
                  : 'border-gray-200 bg-white text-gray-700'
              }`}
            >
              {wholesaleMode ? t.wholesaleMode : t.retailMode}
            </button>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 xl:grid-cols-3">
            {activeProducts.map((p) => {
              const displayPrice =
                wholesaleMode && p.wholesalePrice > 0 ? p.wholesalePrice : p.sellingPrice;
              const outOfStock = p.currentStock <= 0;
              return (
                <button
                  key={p.uuid}
                  disabled={outOfStock}
                  onClick={() => addToCart(p)}
                  className={`flex flex-col justify-between rounded-2xl border p-3.5 text-left transition shadow-sm ${
                    outOfStock
                      ? 'cursor-not-allowed border-gray-200 bg-gray-100 opacity-60'
                      : 'border-gray-200 bg-white hover:border-[#1565C0] hover:shadow-md'
                  }`}
                >
                  <div>
                    <div className="flex items-start justify-between gap-2">
                      <p className="font-bold text-sm text-[#0D2B5C] line-clamp-2">{p.name}</p>
                      <span
                        className={`shrink-0 rounded-lg px-2 py-0.5 font-mono-num text-[11px] font-bold ${
                          outOfStock
                            ? 'bg-red-100 text-red-700'
                            : isProductBelowThreshold(p, state.settings)
                              ? 'bg-amber-100 text-amber-800'
                              : 'bg-emerald-100 text-emerald-700'
                        }`}
                      >
                        {p.currentStock}
                      </span>
                    </div>
                    <p className="mt-1 text-[11px] text-gray-500">
                      {[p.brand, p.modelNumber, p.sku].filter(Boolean).join(' • ') || p.category}
                    </p>
                  </div>
                  <div className="mt-3 flex items-center justify-between">
                    <span className="font-mono-num text-base font-extrabold text-[#1565C0]">
                      {formatBdt(displayPrice)}
                    </span>
                    {p.warrantyPeriod && (
                      <span className="rounded bg-gray-100 px-1.5 py-0.5 text-[10px] text-gray-600">
                        {p.warrantyPeriod}
                      </span>
                    )}
                  </div>
                </button>
              );
            })}
          </div>
          {activeProducts.length === 0 && (
            <div className="rounded-2xl border border-dashed border-gray-300 bg-white p-8 text-center text-xs text-gray-500">
              {state.products.length === 0
                ? state.settings.language === 'bn'
                  ? 'কোনো পণ্য এখনো যোগ করা হয়নি। প্রথমে "পণ্যসমূহ" ট্যাব থেকে পণ্য যোগ করুন বা Firebase সিঙ্ক করুন।'
                  : 'No products found. Add products from the Products tab or pull from Firebase Sync.'
                : 'No matching products.'}
            </div>
          )}
        </div>

        {/* Cart & Checkout */}
        <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm lg:col-span-5">
          <div className="mb-3 flex items-center gap-2 border-b border-gray-100 pb-3">
            <ShoppingCart className="h-5 w-5 text-[#1565C0]" />
            <h2 className="text-sm font-extrabold text-[#0D2B5C]">{t.cart}</h2>
          </div>

          {cart.length === 0 ? (
            <p className="py-8 text-center text-xs text-gray-500">{t.emptyCart}</p>
          ) : (
            <div className="space-y-2.5 max-h-64 overflow-y-auto pr-1">
              {cart.map((line) => (
                <div
                  key={line.product.uuid}
                  className="flex items-center justify-between gap-2 rounded-xl bg-gray-50 p-2.5"
                >
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-xs font-bold text-gray-900">{line.product.name}</p>
                    <p className="font-mono-num text-[11px] text-gray-500">
                      {formatBdt(line.unitPrice)} × {line.quantity} ={' '}
                      <strong className="text-[#0D2B5C]">
                        {formatBdt(line.unitPrice * line.quantity)}
                      </strong>
                    </p>
                  </div>
                  <div className="flex items-center gap-1">
                    <button
                      onClick={() =>
                        setCart((prev) =>
                          prev
                            .map((i) =>
                              i.product.uuid === line.product.uuid
                                ? { ...i, quantity: i.quantity - 1 }
                                : i
                            )
                            .filter((i) => i.quantity > 0)
                        )
                      }
                      className="rounded-lg border border-gray-200 bg-white p-1.5 text-gray-700 hover:bg-gray-100"
                    >
                      <Minus className="h-3.5 w-3.5" />
                    </button>
                    <span className="w-6 text-center font-mono-num text-xs font-bold">
                      {line.quantity}
                    </span>
                    <button
                      onClick={() =>
                        setCart((prev) =>
                          prev.map((i) =>
                            i.product.uuid === line.product.uuid &&
                            i.quantity < line.product.currentStock
                              ? { ...i, quantity: i.quantity + 1 }
                              : i
                          )
                        )
                      }
                      className="rounded-lg border border-gray-200 bg-white p-1.5 text-gray-700 hover:bg-gray-100"
                    >
                      <Plus className="h-3.5 w-3.5" />
                    </button>
                    <button
                      onClick={() =>
                        setCart((prev) => prev.filter((i) => i.product.uuid !== line.product.uuid))
                      }
                      className="ml-1 rounded-lg p-1.5 text-red-500 hover:bg-red-50"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}

          <div className="mt-4 space-y-3 border-t border-gray-200 pt-4 text-xs">
            <div>
              <label className="mb-1 block font-semibold text-gray-600">{t.customer}</label>
              <select
                value={effectiveCustomerUuid}
                onChange={(e) => setCustomerUuid(e.target.value)}
                className="w-full rounded-xl border border-gray-300 px-3 py-2 text-xs focus:border-[#1565C0] focus:outline-none"
              >
                {state.customers.map((c) => (
                  <option key={c.uuid} value={c.uuid}>
                    {c.name} {c.phone ? `(${c.phone})` : ''}
                  </option>
                ))}
              </select>
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className="mb-1 block font-semibold text-gray-600">{t.discount}</label>
                <input
                  type="number"
                  min={0}
                  value={discountInput}
                  onChange={(e) => setDiscountInput(e.target.value)}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num text-xs focus:border-[#1565C0] focus:outline-none"
                />
              </div>
              <div>
                <label className="mb-1 block font-semibold text-gray-600">{t.paidAmount}</label>
                <input
                  type="number"
                  min={0}
                  placeholder={String(grandTotal)}
                  value={paidInput}
                  onChange={(e) => setPaidInput(e.target.value)}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num text-xs focus:border-[#1565C0] focus:outline-none"
                />
              </div>
            </div>

            <div className="grid grid-cols-2 gap-3">
              <div>
                <label className="mb-1 block font-semibold text-gray-600">{t.paymentMethod}</label>
                <select
                  value={paymentMethod}
                  onChange={(e) => setPaymentMethod(e.target.value)}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2 text-xs focus:border-[#1565C0] focus:outline-none"
                >
                  <option value="CASH">Cash</option>
                  <option value="BKASH">bKash</option>
                  <option value="NAGAD">Nagad</option>
                  <option value="ROCKET">Rocket</option>
                  <option value="BANK">Bank</option>
                  <option value="CARD">Card</option>
                  <option value="CUSTOM">Custom</option>
                </select>
              </div>
              <div>
                <label className="mb-1 block font-semibold text-gray-600">{t.notes}</label>
                <input
                  type="text"
                  value={notes}
                  onChange={(e) => setNotes(e.target.value)}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2 text-xs focus:border-[#1565C0] focus:outline-none"
                />
              </div>
            </div>

            {paymentMethod === 'CUSTOM' && (
              <input
                type="text"
                placeholder="Custom payment method..."
                value={customMethod}
                onChange={(e) => setCustomMethod(e.target.value)}
                className="w-full rounded-xl border border-gray-300 px-3 py-2 text-xs focus:border-[#1565C0] focus:outline-none"
              />
            )}

            <div className="rounded-xl bg-[#F6F7FA] p-3 space-y-1">
              <div className="flex justify-between font-bold text-sm text-[#0D2B5C]">
                <span>Grand Total</span>
                <span className="font-mono-num">{formatBdt(grandTotal)}</span>
              </div>
              {dueAmount > 0 && (
                <div className="flex justify-between text-xs font-bold text-[#D97706]">
                  <span>{t.dueAmount}</span>
                  <span className="font-mono-num">{formatBdt(dueAmount)}</span>
                </div>
              )}
            </div>

            <button
              disabled={cart.length === 0}
              onClick={handleCheckout}
              className="w-full rounded-xl bg-[#1565C0] py-3 text-sm font-extrabold text-white shadow-sm hover:bg-[#0D2B5C] disabled:opacity-40"
            >
              {t.completeSale}
            </button>
          </div>
        </div>
      </div>

      {/* Recent Invoices */}
      {state.sales.length > 0 && (
        <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
          <h3 className="mb-3 text-sm font-bold text-[#0D2B5C]">{t.recentSales}</h3>
          <div className="space-y-2">
            {state.sales.slice(0, 10).map((s) => (
              <div
                key={s.uuid}
                className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-gray-100 bg-gray-50/70 px-3.5 py-2.5 text-xs"
              >
                <div>
                  <span className="font-mono-num font-bold text-[#0D2B5C]">{s.invoiceNumber}</span>
                  <span className="mx-2 text-gray-300">|</span>
                  <span className="font-medium text-gray-800">{s.customerName}</span>
                  <span className="ml-2 text-gray-400">
                    {formatDateTime(s.saleDate, state.settings.language)}
                  </span>
                </div>
                <div className="flex items-center gap-3">
                  <span className="font-mono-num font-bold text-gray-900">
                    {formatBdt(s.grandTotal)}
                  </span>
                  <button
                    onClick={() => setActiveInvoice(s)}
                    className="flex items-center gap-1 rounded-lg bg-[#DCE8FF] px-2.5 py-1.5 font-semibold text-[#1565C0] hover:bg-[#1565C0] hover:text-white"
                  >
                    <Printer className="h-3.5 w-3.5" />
                    {t.printInvoice}
                  </button>
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {scannerOpen && (
        <BarcodeScannerModal
          title={t.cameraScan}
          t={t}
          continuousDefault
          cartCount={cart.reduce((sum, item) => sum + item.quantity, 0)}
          cartTotalFormatted={formatBdt(grandTotal)}
          lastFeedback={scanFeedback}
          onDetected={handleBarcodeMatch}
          onClose={() => {
            setScannerOpen(false);
            setScanFeedback(null);
          }}
        />
      )}

      {activeInvoice && (
        <InvoiceModal
          sale={activeInvoice}
          settings={state.settings}
          lang={state.settings.language}
          onClose={() => setActiveInvoice(null)}
        />
      )}
    </div>
  );
}
