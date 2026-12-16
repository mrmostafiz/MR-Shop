import { Suspense, lazy, useDeferredValue, useEffect, useMemo, useRef, useState } from 'react';
import { Languages, Camera, Minus, Plus, Printer, ScanBarcode, Search, ShoppingCart, Trash2 } from 'lucide-react';
import { InvoiceModal } from '../components/InvoiceModal';
import {
  formatBdt,
  formatDateTime,
  localizeInvoiceCustomerName,
  localizePaymentMethod,
  type WebStrings,
} from '../i18n/strings';
import type { LanguageCode, Product, Sale, ShopAccount, ShopState } from '../types';
import { attachHardwareBarcodeScanner, queryHidScannerSupport } from '../utils/hardwareScanner';
import { isProductBelowThreshold } from '../utils/inventoryAlerts';
import { hasPermission } from '../utils/rolePermissions';

import {
  findProductByScan,
  findProductByScanCandidates,
  normalizeBarcodeInput,
} from '../utils/barcodeMatch';

const LazyBarcodeScannerModal = lazy(() =>
  import('../components/BarcodeScannerModal').then((m) => ({ default: m.BarcodeScannerModal }))
);

interface Props {
  state: ShopState;
  currentAccount: ShopAccount | null;
  t: WebStrings;
  onSetInvoiceLanguage: (lang: LanguageCode) => void;
  onCompleteSale: (params: {
    cart: Array<{ product: Product; quantity: number; unitPrice: number }>;
    customerUuid: string;
    walkInCustomerName?: string;
    discountAmount: number;
    paidAmount: number;
    paymentMethod: string;
    customPaymentMethod: string;
    notes: string;
  }) => Sale | null;
}

export function PosPage({ state, currentAccount, t, onSetInvoiceLanguage, onCompleteSale }: Props) {
  const canCreateSales = hasPermission(currentAccount, 'CREATE_SALES');
  const canViewAllSales = hasPermission(currentAccount, 'VIEW_ALL_SALES');
  const [search, setSearch] = useState('');
  const deferredSearch = useDeferredValue(search);
  const [visibleLimit, setVisibleLimit] = useState(60);
  const [wholesaleMode, setWholesaleMode] = useState(false);
  const [cart, setCart] = useState<Array<{ product: Product; quantity: number; unitPrice: number }>>([]);
  const cartRef = useRef(cart);
  cartRef.current = cart;
  const [qtyDrafts, setQtyDrafts] = useState<Record<string, string>>({});
  const [customerUuid, setCustomerUuid] = useState('');
  const [walkInName, setWalkInName] = useState('');
  const [discountInput, setDiscountInput] = useState('0');
  const [paidInput, setPaidInput] = useState('');
  const [paymentMethod, setPaymentMethod] = useState('CASH');
  const [customMethod, setCustomMethod] = useState('');
  const [notes, setNotes] = useState('');
  const [scannerOpen, setScannerOpen] = useState(false);
  const [scanFeedback, setScanFeedback] = useState<{ ok: boolean; text: string } | null>(null);
  const [cartBanner, setCartBanner] = useState<{ ok: boolean; text: string } | null>(null);
  const [lastAddedUuid, setLastAddedUuid] = useState<string | null>(null);
  const [activeInvoice, setActiveInvoice] = useState<Sale | null>(null);
  const [hidDeviceNames, setHidDeviceNames] = useState<string[]>([]);
  const scanCallbackRef = useRef<(codes: string[], keepOpen?: boolean) => void>(() => undefined);

  useEffect(() => {
    if (!lastAddedUuid) return;
    const id = window.setTimeout(() => setLastAddedUuid(null), 1800);
    return () => window.clearTimeout(id);
  }, [lastAddedUuid, cart]);

  useEffect(() => {
    if (!cartBanner) return;
    const id = window.setTimeout(() => setCartBanner(null), 2800);
    return () => window.clearTimeout(id);
  }, [cartBanner]);

  useEffect(() => {
    let active = true;
    void queryHidScannerSupport().then((info) => {
      if (active && info.deviceNames.length > 0) {
        setHidDeviceNames(info.deviceNames);
      }
    });
    const cleanup = attachHardwareBarcodeScanner({
      enabled: canCreateSales && !scannerOpen,
      onBarcode: (code) => {
        scanCallbackRef.current([code], true);
      },
    });
    return () => {
      active = false;
      cleanup();
    };
  }, [canCreateSales, scannerOpen]);

  const savedCustomers = useMemo(
    () => state.customers.filter((c) => !c.isDefault),
    [state.customers]
  );

  const activeProducts = useMemo(() => {
    const q = deferredSearch.trim().toLowerCase();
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
  }, [state.products, deferredSearch]);

  const visibleProducts = useMemo(
    () => activeProducts.slice(0, visibleLimit),
    [activeProducts, visibleLimit]
  );

  const effectiveSavedCustomerUuid = useMemo(() => {
    if (customerUuid && savedCustomers.some((c) => c.uuid === customerUuid)) {
      return customerUuid;
    }
    return '';
  }, [customerUuid, savedCustomers]);

  const subtotal = cart.reduce((sum, item) => sum + item.unitPrice * item.quantity, 0);
  const discount = Math.max(0, Math.min(subtotal, Number(discountInput) || 0));
  const grandTotal = Math.max(0, subtotal - discount);
  const paidAmount = paidInput === '' ? grandTotal : Math.max(0, Math.min(grandTotal, Number(paidInput) || 0));
  const dueAmount = Math.max(0, grandTotal - paidAmount);

  function addToCartChecked(prod: Product): { ok: boolean; text: string } {
    if (!canCreateSales) {
      const fb = { ok: false, text: t.permissionRestrictedNotice };
      setCartBanner(fb);
      return fb;
    }
    if (prod.currentStock <= 0) {
      const fb = { ok: false, text: `${t.outOfStockMsg}: ${prod.name}` };
      setCartBanner(fb);
      return fb;
    }
    const currentCart = cartRef.current;
    const existing = currentCart.find((i) => i.product.uuid === prod.uuid);
    if (existing && existing.quantity >= prod.currentStock) {
      const fb = { ok: false, text: `${t.stockLimitReachedMsg}: ${prod.name} (${prod.currentStock})` };
      setCartBanner(fb);
      return fb;
    }
    const nextQty = (existing?.quantity ?? 0) + 1;
    const price = wholesaleMode && prod.wholesalePrice > 0 ? prod.wholesalePrice : prod.sellingPrice;
    const updatedCart = existing
      ? currentCart.map((i) =>
          i.product.uuid === prod.uuid ? { ...i, product: prod, unitPrice: price, quantity: nextQty } : i
        )
      : [...currentCart, { product: prod, quantity: 1, unitPrice: price }];
    cartRef.current = updatedCart;
    setCart(updatedCart);
    setQtyDrafts((prev) => {
      if (!(prod.uuid in prev)) return prev;
      const next = { ...prev };
      delete next[prod.uuid];
      return next;
    });
    setLastAddedUuid(prod.uuid);
    const fb = { ok: true, text: `${t.addedToCartPrefix}: ${prod.name} (×${nextQty})` };
    setCartBanner(fb);
    return fb;
  }

  function addToCart(prod: Product) {
    addToCartChecked(prod);
  }

  function setCartQuantity(
    productUuid: string,
    targetQty: number,
    maxStock: number
  ): { applied: number; clamped: boolean } {
    const safeMax = Math.max(1, maxStock);
    const truncated = Math.trunc(targetQty);
    const clamped = truncated > safeMax;
    const applied = Math.max(1, Math.min(safeMax, truncated));
    setCart((prev) => {
      const next = prev.map((i) => (i.product.uuid === productUuid ? { ...i, quantity: applied } : i));
      cartRef.current = next;
      return next;
    });
    return { applied, clamped };
  }

  function handleBarcodeMatchCandidates(codes: string[], keepOpen = false) {
    const match = findProductByScanCandidates(state.products, codes, true);
    if (match) {
      const feedback = addToCartChecked(match);
      setScanFeedback(feedback);
      setSearch('');
    } else {
      const cleanCode = normalizeBarcodeInput(codes[0] ?? '');
      const feedback = { ok: false, text: `${t.productNotFoundMsg}: ${cleanCode}` };
      setScanFeedback(feedback);
      setCartBanner(feedback);
      if (!keepOpen) {
        setSearch(cleanCode);
      }
    }
    if (!keepOpen) {
      setScannerOpen(false);
    }
  }
  scanCallbackRef.current = handleBarcodeMatchCandidates;

  function handleCheckout() {
    if (!canCreateSales || cart.length === 0) return;
    const sale = onCompleteSale({
      cart,
      customerUuid: effectiveSavedCustomerUuid,
      walkInCustomerName: effectiveSavedCustomerUuid ? undefined : walkInName,
      discountAmount: discount,
      paidAmount,
      paymentMethod,
      customPaymentMethod: paymentMethod === 'CUSTOM' ? customMethod : '',
      notes,
    });
    if (sale) {
      cartRef.current = [];
      setCart([]);
      setQtyDrafts({});
      setCustomerUuid('');
      setWalkInName('');
      setDiscountInput('0');
      setPaidInput('');
      setNotes('');
      setActiveInvoice(sale);
    }
  }

  const visibleSales = useMemo(() => {
    if (canViewAllSales || !currentAccount) return state.sales.slice(0, 10);
    const idCandidates = new Set(
      [currentAccount.fullName, currentAccount.username, state.settings.operatorName]
        .map((x) => x.trim().toLowerCase())
        .filter(Boolean)
    );
    return state.sales
      .filter((s) => idCandidates.has((s.userId || '').trim().toLowerCase()))
      .slice(0, 10);
  }, [state.sales, canViewAllSales, currentAccount, state.settings.operatorName]);

  return (
    <div className="space-y-5">
      {!canCreateSales && (
        <div className="rounded-2xl border border-amber-300 bg-amber-50 px-4 py-3 text-xs font-bold text-amber-900">
          {t.permissionRestrictedNotice}
        </div>
      )}
      <div className="grid grid-cols-1 gap-5 lg:grid-cols-12">
        {/* Product Grid */}
        <div className="space-y-4 lg:col-span-7">
          <div className="flex flex-wrap items-center gap-2 rounded-2xl border border-gray-200 bg-white p-3 shadow-sm">
            <div className="relative flex-1 min-w-[200px]">
              <Search className="absolute left-3 top-2.5 h-4 w-4 text-gray-400" />
              <input
                type="text"
                data-pos-barcode-input="true"
                value={search}
                onChange={(e) => {
                  setSearch(e.target.value);
                  setVisibleLimit(60);
                }}
                onKeyDown={(e) => {
                  if (e.key === 'Enter' && search.trim()) {
                    const exact = findProductByScan(state.products, search, true);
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
              onClick={() => {
                const nextWholesale = !wholesaleMode;
                setWholesaleMode(nextWholesale);
                setCart((prev) => {
                  const next = prev.map((line) => ({
                    ...line,
                    unitPrice:
                      nextWholesale && line.product.wholesalePrice > 0
                        ? line.product.wholesalePrice
                        : line.product.sellingPrice,
                  }));
                  cartRef.current = next;
                  return next;
                });
              }}
              className={`rounded-xl px-3.5 py-2 text-xs font-bold border ${
                wholesaleMode
                  ? 'border-[#1565C0] bg-[#1565C0] text-white'
                  : 'border-gray-200 bg-white text-gray-700'
              }`}
            >
              {wholesaleMode ? t.wholesaleMode : t.retailMode}
            </button>

            <span
              className="inline-flex items-center gap-1.5 rounded-xl border border-emerald-200 bg-emerald-50 px-2.5 py-1.5 text-[11px] font-bold text-emerald-800"
              title={hidDeviceNames.join(', ') || t.scannerAutoReadyLabel}
            >
              <ScanBarcode className="h-3.5 w-3.5 shrink-0 text-[#0E9F6E]" />
              <span>
                {t.scannerAutoReadyLabel}
                {hidDeviceNames.length > 0 ? ` (${hidDeviceNames.length})` : ''}
              </span>
            </span>
          </div>

          <div className="grid grid-cols-2 gap-2 sm:grid-cols-3">
            {visibleProducts.map((p) => {
              const displayPrice =
                wholesaleMode && p.wholesalePrice > 0 ? p.wholesalePrice : p.sellingPrice;
              const outOfStock = p.currentStock <= 0;
              return (
                <button
                  key={p.uuid}
                  disabled={outOfStock || !canCreateSales}
                  onClick={() => addToCart(p)}
                  className={`flex flex-col justify-between rounded-xl border px-3 py-2 text-left transition shadow-xs ${
                    outOfStock
                      ? 'cursor-not-allowed border-gray-200 bg-gray-100 opacity-60'
                      : 'border-gray-200 bg-white hover:border-[#1565C0] hover:shadow-sm'
                  }`}
                >
                  <div>
                    <div className="flex items-center justify-between gap-1.5">
                      <p className="truncate font-bold text-xs text-[#0D2B5C]">{p.name}</p>
                      <span
                        className={`shrink-0 rounded-md px-1.5 py-0.5 font-mono-num text-[10px] font-bold ${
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
                    {(p.brand || p.sku || p.category) && (
                      <p className="mt-0.5 truncate text-[10px] text-gray-500">
                        {[p.brand, p.sku].filter(Boolean).join(' • ') || p.category}
                      </p>
                    )}
                  </div>
                  <div className="mt-1.5 flex items-center justify-between gap-1">
                    <span className="font-mono-num text-sm font-extrabold text-[#1565C0]">
                      {formatBdt(displayPrice)}
                    </span>
                    {p.warrantyPeriod && (
                      <span className="truncate rounded bg-gray-100 px-1 py-0.5 text-[9px] text-gray-600">
                        {p.warrantyPeriod}
                      </span>
                    )}
                  </div>
                </button>
              );
            })}
          </div>
          {activeProducts.length > visibleProducts.length && (
            <button
              type="button"
              onClick={() => setVisibleLimit((v) => v + 60)}
              className="w-full rounded-xl border border-gray-200 bg-white py-2 text-xs font-bold text-[#1565C0] hover:bg-gray-50"
            >
              +{Math.min(60, activeProducts.length - visibleProducts.length)} ({activeProducts.length - visibleProducts.length} more)
            </button>
          )}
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
          <div className="mb-3 flex items-center justify-between gap-2 border-b border-gray-100 pb-3">
            <div className="flex items-center gap-2">
              <ShoppingCart className="h-5 w-5 text-[#1565C0]" />
              <h2 className="text-sm font-extrabold text-[#0D2B5C]">
                {t.cart}
                {cart.length > 0 && (
                  <span className="ml-1.5 font-mono-num text-xs font-bold text-[#1565C0]">
                    ({cart.length} • ×{cart.reduce((s, i) => s + i.quantity, 0)})
                  </span>
                )}
              </h2>
            </div>
            <button
              type="button"
              onClick={() => {
                setScanFeedback(null);
                setScannerOpen(true);
              }}
              className="inline-flex items-center gap-1 rounded-lg bg-blue-50 px-2.5 py-1 text-[11px] font-bold text-[#1565C0] hover:bg-blue-100"
            >
              <Camera className="h-3.5 w-3.5" />
              {t.cameraScan}
            </button>
          </div>

          {cartBanner && (
            <div
              className={`mb-2.5 rounded-xl px-3 py-2 text-xs font-bold ${
                cartBanner.ok
                  ? 'bg-emerald-50 text-emerald-700 border border-emerald-200'
                  : 'bg-red-50 text-red-700 border border-red-200'
              }`}
            >
              {cartBanner.text}
            </div>
          )}

          {cart.length === 0 ? (
            <p className="py-8 text-center text-xs text-gray-500">{t.emptyCart}</p>
          ) : (
            <div className="space-y-2.5 max-h-64 overflow-y-auto pr-1">
              {cart.map((line) => (
                <div
                  key={line.product.uuid}
                  className={`flex items-center justify-between gap-2 rounded-xl p-2.5 transition-colors ${
                    lastAddedUuid === line.product.uuid
                      ? 'bg-emerald-50 border border-emerald-300'
                      : 'bg-gray-50 border border-transparent'
                  }`}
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
                      type="button"
                      onClick={() => {
                        setQtyDrafts((prev) => {
                          const next = { ...prev };
                          delete next[line.product.uuid];
                          return next;
                        });
                        setCart((prev) => {
                          const next = prev
                            .map((i) =>
                              i.product.uuid === line.product.uuid
                                ? { ...i, quantity: i.quantity - 1 }
                                : i
                            )
                            .filter((i) => i.quantity > 0);
                          cartRef.current = next;
                          return next;
                        });
                      }}
                      className="rounded-lg border border-gray-200 bg-white p-1.5 text-gray-700 hover:bg-gray-100"
                    >
                      <Minus className="h-3.5 w-3.5" />
                    </button>
                    <input
                      type="text"
                      inputMode="numeric"
                      aria-label={`${line.product.name} quantity`}
                      value={qtyDrafts[line.product.uuid] ?? String(line.quantity)}
                      onChange={(e) => {
                        const raw = e.target.value.replace(/[^0-9]/g, '').slice(0, 5);
                        if (raw === '') {
                          setQtyDrafts((prev) => ({ ...prev, [line.product.uuid]: '' }));
                          return;
                        }
                        const parsed = parseInt(raw, 10);
                        if (!Number.isFinite(parsed) || parsed < 1) {
                          setQtyDrafts((prev) => ({ ...prev, [line.product.uuid]: '' }));
                          return;
                        }
                        const res = setCartQuantity(line.product.uuid, parsed, line.product.currentStock);
                        if (res.clamped) {
                          setQtyDrafts((prev) => ({
                            ...prev,
                            [line.product.uuid]: String(res.applied),
                          }));
                          setCartBanner({
                            ok: false,
                            text: `${t.stockLimitReachedMsg}: ${line.product.name} (${line.product.currentStock})`,
                          });
                        } else {
                          setQtyDrafts((prev) => ({ ...prev, [line.product.uuid]: raw }));
                        }
                      }}
                      onKeyDown={(e) => {
                        if (e.key === 'Enter') {
                          e.currentTarget.blur();
                        }
                      }}
                      onBlur={() => {
                        const raw = qtyDrafts[line.product.uuid];
                        if (raw !== undefined) {
                          const parsed = parseInt(raw, 10);
                          if (Number.isFinite(parsed) && parsed >= 1) {
                            setCartQuantity(line.product.uuid, parsed, line.product.currentStock);
                          }
                          setQtyDrafts((prev) => {
                            const next = { ...prev };
                            delete next[line.product.uuid];
                            return next;
                          });
                        }
                      }}
                      className="w-14 rounded-lg border border-gray-300 bg-white py-1 text-center font-mono-num text-xs font-bold text-[#0D2B5C] focus:border-[#1565C0] focus:outline-none"
                    />
                    <button
                      type="button"
                      onClick={() => {
                        setQtyDrafts((prev) => {
                          const next = { ...prev };
                          delete next[line.product.uuid];
                          return next;
                        });
                        if (line.quantity >= line.product.currentStock) {
                          setCartBanner({
                            ok: false,
                            text: `${t.stockLimitReachedMsg}: ${line.product.name} (${line.product.currentStock})`,
                          });
                          return;
                        }
                        setCart((prev) => {
                          const next = prev.map((i) =>
                            i.product.uuid === line.product.uuid &&
                            i.quantity < line.product.currentStock
                              ? { ...i, quantity: i.quantity + 1 }
                              : i
                          );
                          cartRef.current = next;
                          return next;
                        });
                      }}
                      className="rounded-lg border border-gray-200 bg-white p-1.5 text-gray-700 hover:bg-gray-100"
                    >
                      <Plus className="h-3.5 w-3.5" />
                    </button>
                    <button
                      type="button"
                      onClick={() => {
                        setQtyDrafts((prev) => {
                          const next = { ...prev };
                          delete next[line.product.uuid];
                          return next;
                        });
                        setCart((prev) => {
                          const next = prev.filter((i) => i.product.uuid !== line.product.uuid);
                          cartRef.current = next;
                          return next;
                        });
                      }}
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
            <div className="space-y-2">
              <label className="block font-semibold text-gray-600">{t.customer}</label>
              <select
                value={effectiveSavedCustomerUuid}
                onChange={(e) => setCustomerUuid(e.target.value)}
                className="w-full rounded-xl border border-gray-300 px-3 py-2 text-xs focus:border-[#1565C0] focus:outline-none"
              >
                <option value="">{t.walkInDropdownOption}</option>
                {savedCustomers.map((c) => (
                  <option key={c.uuid} value={c.uuid}>
                    {c.name} {c.phone ? `(${c.phone})` : ''}
                  </option>
                ))}
              </select>
              {!effectiveSavedCustomerUuid && (
                <input
                  type="text"
                  value={walkInName}
                  onChange={(e) => setWalkInName(e.target.value)}
                  placeholder={t.walkInNamePlaceholder}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2 text-xs focus:border-[#1565C0] focus:outline-none"
                />
              )}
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
                  <option value="CASH">{localizePaymentMethod('CASH', '', state.settings.language)}</option>
                  <option value="BKASH">{localizePaymentMethod('BKASH', '', state.settings.language)}</option>
                  <option value="NAGAD">{localizePaymentMethod('NAGAD', '', state.settings.language)}</option>
                  <option value="ROCKET">{localizePaymentMethod('ROCKET', '', state.settings.language)}</option>
                  <option value="BANK">{localizePaymentMethod('BANK', '', state.settings.language)}</option>
                  <option value="CARD">{localizePaymentMethod('CARD', '', state.settings.language)}</option>
                  <option value="CUSTOM">{localizePaymentMethod('CUSTOM', '', state.settings.language)}</option>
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
                placeholder={t.customPaymentPlaceholder}
                value={customMethod}
                onChange={(e) => setCustomMethod(e.target.value)}
                className="w-full rounded-xl border border-gray-300 px-3 py-2 text-xs focus:border-[#1565C0] focus:outline-none"
              />
            )}

            {/* Invoice Language Switcher above Grand Total */}
            <div className="flex items-center justify-between gap-2 rounded-xl border border-gray-200 bg-white px-3 py-2">
              <span className="flex items-center gap-1.5 font-semibold text-gray-700">
                <Languages className="h-3.5 w-3.5 text-[#1565C0]" />
                {t.invoiceLanguageLabel}
              </span>
              <div className="inline-flex rounded-lg bg-gray-100 p-0.5 text-[11px] font-bold">
                <button
                  type="button"
                  onClick={() => onSetInvoiceLanguage('bn')}
                  className={`rounded-md px-2.5 py-1 transition ${
                    state.settings.invoiceLanguage === 'bn'
                      ? 'bg-[#1565C0] text-white shadow-xs'
                      : 'text-gray-600 hover:text-gray-900'
                  }`}
                >
                  বাংলা
                </button>
                <button
                  type="button"
                  onClick={() => onSetInvoiceLanguage('en')}
                  className={`rounded-md px-2.5 py-1 transition ${
                    state.settings.invoiceLanguage === 'en'
                      ? 'bg-[#1565C0] text-white shadow-xs'
                      : 'text-gray-600 hover:text-gray-900'
                  }`}
                >
                  English
                </button>
              </div>
            </div>

            <div className="rounded-xl bg-[#F6F7FA] p-3 space-y-1">
              <div className="flex justify-between font-bold text-sm text-[#0D2B5C]">
                <span>{t.invoiceGrandTotalLabel}</span>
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
              disabled={cart.length === 0 || !canCreateSales}
              onClick={handleCheckout}
              className="w-full rounded-xl bg-[#1565C0] py-3 text-sm font-extrabold text-white shadow-sm hover:bg-[#0D2B5C] disabled:opacity-40"
            >
              {t.completeSale}
            </button>
          </div>
        </div>
      </div>

      {/* Recent Invoices */}
      {visibleSales.length > 0 && (
        <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-sm">
          <h3 className="mb-3 text-sm font-bold text-[#0D2B5C]">{t.recentSales}</h3>
          <div className="space-y-2">
            {visibleSales.map((s) => (
              <div
                key={s.uuid}
                className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-gray-100 bg-gray-50/70 px-3.5 py-2.5 text-xs"
              >
                <div>
                  <span className="font-mono-num font-bold text-[#0D2B5C]">{s.invoiceNumber}</span>
                  <span className="mx-2 text-gray-300">|</span>
                  <span className="font-medium text-gray-800">
                    {localizeInvoiceCustomerName(s.customerName, state.settings.language)}
                  </span>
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
        <Suspense fallback={null}>
          <LazyBarcodeScannerModal
            title={t.cameraScan}
            t={t}
            continuousDefault={false}
            cartCount={cart.reduce((sum, item) => sum + item.quantity, 0)}
            cartTotalFormatted={formatBdt(grandTotal)}
            cartItems={cart.map((item) => ({
              uuid: item.product.uuid,
              name: item.product.name,
              quantity: item.quantity,
              lineTotal: formatBdt(item.unitPrice * item.quantity),
            }))}
            lastFeedback={scanFeedback}
            onDetected={(code, keepOpen) => handleBarcodeMatchCandidates([code], keepOpen)}
            onCandidatesDetected={handleBarcodeMatchCandidates}
            onClose={() => {
              setScannerOpen(false);
              setScanFeedback(null);
            }}
          />
        </Suspense>
      )}

      {activeInvoice && (
        <InvoiceModal
          sale={activeInvoice}
          settings={state.settings}
          lang={state.settings.language}
          onChangeInvoiceLanguage={onSetInvoiceLanguage}
          onClose={() => setActiveInvoice(null)}
        />
      )}
    </div>
  );
}
