import { Suspense, lazy, useDeferredValue, useMemo, useState } from 'react';
import { Camera, Download, Edit3, Plus, Search, Trash2, X } from 'lucide-react';
import { downloadCsv } from '../db/storage';
import { formatBdt, type WebStrings } from '../i18n/strings';
import type { Product, ShopAccount, ShopState } from '../types';
import {
  findProductByScanCandidates,
  normalizeBarcodeInput,
} from '../utils/barcodeMatch';
import { isProductBelowThreshold } from '../utils/inventoryAlerts';
import { hasPermission } from '../utils/rolePermissions';

interface Props {
  state: ShopState;
  currentAccount: ShopAccount | null;
  t: WebStrings;
  onSaveProduct: (
    input: Omit<Product, 'uuid' | 'createdAt' | 'updatedAt' | 'syncStatus'> & { uuid?: string }
  ) => void;
  onDeleteProduct: (uuid: string) => void;
}

const emptyForm = {
  uuid: '',
  name: '',
  sku: '',
  barcode: '',
  category: '',
  brand: '',
  modelNumber: '',
  purchasePrice: '',
  sellingPrice: '',
  wholesalePrice: '',
  currentStock: '',
  minStockAlert: '5',
  supplierName: '',
  warrantyPeriod: '',
  serialOrImei: '',
};

const LazyBarcodeScannerModal = lazy(() =>
  import('../components/BarcodeScannerModal').then((m) => ({ default: m.BarcodeScannerModal }))
);

export function ProductsPage({ state, currentAccount, t, onSaveProduct, onDeleteProduct }: Props) {
  const canViewProfit = hasPermission(currentAccount, 'VIEW_PROFIT');
  const canManageProducts = hasPermission(currentAccount, 'MANAGE_PRODUCTS');
  const [search, setSearch] = useState('');
  const deferredSearch = useDeferredValue(search);
  const [visibleLimit, setVisibleLimit] = useState(60);
  const [categoryFilter, setCategoryFilter] = useState('ALL');
  const [modalOpen, setModalOpen] = useState(false);
  const [form, setForm] = useState(emptyForm);
  const [scannerMode, setScannerMode] = useState<'lookup' | 'field' | null>(null);

  const categories = useMemo(() => {
    const set = new Set<string>();
    state.products.forEach((p) => {
      if (p.category.trim()) set.add(p.category.trim());
    });
    return ['ALL', ...Array.from(set)];
  }, [state.products]);

  const filtered = useMemo(() => {
    const q = deferredSearch.trim().toLowerCase();
    return state.products.filter((p) => {
      if (categoryFilter !== 'ALL' && p.category !== categoryFilter) return false;
      if (!q) return true;
      return (
        p.name.toLowerCase().includes(q) ||
        p.sku.toLowerCase().includes(q) ||
        p.barcode.toLowerCase().includes(q) ||
        p.serialOrImei.toLowerCase().includes(q) ||
        p.brand.toLowerCase().includes(q)
      );
    });
  }, [state.products, deferredSearch, categoryFilter]);

  const visibleProducts = useMemo(() => filtered.slice(0, visibleLimit), [filtered, visibleLimit]);

  function openNew(prefillBarcode = '') {
    setForm({
      ...emptyForm,
      barcode: prefillBarcode,
      minStockAlert: String(Math.max(1, state.settings.defaultMinStockThreshold || 5)),
    });
    setModalOpen(true);
  }

  function openEdit(p: Product) {
    setForm({
      uuid: p.uuid,
      name: p.name,
      sku: p.sku,
      barcode: p.barcode,
      category: p.category,
      brand: p.brand,
      modelNumber: p.modelNumber,
      purchasePrice: String(p.purchasePrice),
      sellingPrice: String(p.sellingPrice),
      wholesalePrice: String(p.wholesalePrice),
      currentStock: String(p.currentStock),
      minStockAlert: String(p.minStockAlert),
      supplierName: p.supplierName,
      warrantyPeriod: p.warrantyPeriod,
      serialOrImei: p.serialOrImei,
    });
    setModalOpen(true);
  }

  function handleBarcodeCandidatesScanned(rawCodes: string[]) {
    const clean = normalizeBarcodeInput(rawCodes[0] ?? '');
    if (scannerMode === 'field') {
      if (clean) setForm((prev) => ({ ...prev, barcode: clean }));
      setScannerMode(null);
      return;
    }
    const existing = findProductByScanCandidates(state.products, rawCodes, false);
    setScannerMode(null);
    if (existing) {
      openEdit(existing);
    } else {
      openNew(clean);
    }
  }

  function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (!form.name.trim()) return;
    const shopDefault = Math.max(1, state.settings.defaultMinStockThreshold || 5);
    const parsedMinAlert = form.minStockAlert.trim() === '' ? Number.NaN : Number(form.minStockAlert);
    const effectiveMinAlert =
      Number.isFinite(parsedMinAlert) && parsedMinAlert >= 1 ? Math.trunc(parsedMinAlert) : shopDefault;
    onSaveProduct({
      uuid: form.uuid || undefined,
      name: form.name.trim(),
      sku: form.sku.trim(),
      barcode: form.barcode.trim(),
      category: form.category.trim() || 'Electronics',
      brand: form.brand.trim(),
      modelNumber: form.modelNumber.trim(),
      purchasePrice: Number(form.purchasePrice) || 0,
      sellingPrice: Number(form.sellingPrice) || 0,
      wholesalePrice: Number(form.wholesalePrice) || 0,
      currentStock: Math.max(0, Math.trunc(Number(form.currentStock) || 0)),
      minStockAlert: effectiveMinAlert,
      supplierName: form.supplierName.trim(),
      warrantyPeriod: form.warrantyPeriod.trim(),
      serialOrImei: form.serialOrImei.trim(),
      status: 'ACTIVE',
    });
    setModalOpen(false);
  }

  function handleExportCsv() {
    const headers = canViewProfit
      ? ['Name', 'SKU', 'Barcode', 'Category', 'Brand', 'Purchase', 'Selling', 'Wholesale', 'Stock', 'MinAlert']
      : ['Name', 'SKU', 'Barcode', 'Category', 'Brand', 'Selling', 'Wholesale', 'Stock', 'MinAlert'];
    downloadCsv(
      'mr-shop-products.csv',
      headers,
      filtered.map((p) =>
        canViewProfit
          ? [
              p.name,
              p.sku,
              p.barcode,
              p.category,
              p.brand,
              p.purchasePrice,
              p.sellingPrice,
              p.wholesalePrice,
              p.currentStock,
              p.minStockAlert,
            ]
          : [
              p.name,
              p.sku,
              p.barcode,
              p.category,
              p.brand,
              p.sellingPrice,
              p.wholesalePrice,
              p.currentStock,
              p.minStockAlert,
            ]
      )
    );
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border border-gray-200 bg-white p-3.5 shadow-sm">
        <div className="flex flex-1 flex-wrap items-center gap-2 min-w-[240px]">
          <div className="relative flex-1 min-w-[200px]">
            <Search className="absolute left-3 top-2.5 h-4 w-4 text-gray-400" />
            <input
              type="text"
              value={search}
              onChange={(e) => {
                setSearch(e.target.value);
                setVisibleLimit(60);
              }}
              placeholder={t.searchProductsOrBarcode}
              className="w-full rounded-xl border border-gray-200 bg-gray-50 py-2 pl-9 pr-3 text-sm focus:border-[#1565C0] focus:bg-white focus:outline-none"
            />
          </div>
          {canManageProducts && (
            <button
              type="button"
              onClick={() => setScannerMode('lookup')}
              className="flex items-center gap-1.5 rounded-xl bg-[#0D2B5C] px-3 py-2 text-xs font-bold text-white hover:bg-[#1565C0]"
              title={t.cameraScan}
            >
              <Camera className="h-4 w-4" />
              <span>{t.scanProductLabel}</span>
            </button>
          )}
          <select
            value={categoryFilter}
            onChange={(e) => setCategoryFilter(e.target.value)}
            className="rounded-xl border border-gray-200 bg-gray-50 px-3 py-2 text-xs font-semibold text-gray-700"
          >
            {categories.map((cat) => (
              <option key={cat} value={cat}>
                {cat === 'ALL' ? t.allCategories : cat}
              </option>
            ))}
          </select>
        </div>

        <div className="flex items-center gap-2">
          <button
            onClick={handleExportCsv}
            className="flex items-center gap-1.5 rounded-xl border border-gray-200 bg-white px-3.5 py-2 text-xs font-bold text-gray-700 hover:bg-gray-50"
          >
            <Download className="h-4 w-4" />
            {t.exportCsv}
          </button>
          {canManageProducts && (
            <button
              onClick={() => openNew()}
              className="flex items-center gap-1.5 rounded-xl bg-[#1565C0] px-4 py-2 text-xs font-bold text-white shadow-sm hover:bg-[#0D2B5C]"
            >
              <Plus className="h-4 w-4" />
              {t.addProduct}
            </button>
          )}
        </div>
      </div>

      <div className="overflow-x-auto rounded-2xl border border-gray-200 bg-white shadow-sm">
        <table className="w-full text-left text-xs">
          <thead>
            <tr className="border-b border-gray-200 bg-gray-50 text-gray-600">
              <th className="px-4 py-3">Product</th>
              <th className="px-4 py-3">{t.category}</th>
              {canViewProfit && <th className="px-4 py-3 text-right">{t.purchasePrice}</th>}
              <th className="px-4 py-3 text-right">{t.price}</th>
              <th className="px-4 py-3 text-right">{t.wholesalePrice}</th>
              <th className="px-4 py-3 text-center">{t.stock}</th>
              {canManageProducts && <th className="px-4 py-3 text-right">Actions</th>}
            </tr>
          </thead>
          <tbody>
            {visibleProducts.map((p) => (
              <tr key={p.uuid} className="border-b border-gray-100 hover:bg-gray-50/70">
                <td className="px-4 py-3">
                  <p className="font-bold text-[#0D2B5C]">{p.name}</p>
                  <p className="text-[11px] text-gray-500">
                    {[p.brand, p.modelNumber, p.sku, p.barcode].filter(Boolean).join(' • ')}
                  </p>
                </td>
                <td className="px-4 py-3 text-gray-600">{p.category}</td>
                {canViewProfit && (
                  <td className="px-4 py-3 text-right font-mono-num">{formatBdt(p.purchasePrice)}</td>
                )}
                <td className="px-4 py-3 text-right font-mono-num font-bold text-[#1565C0]">
                  {formatBdt(p.sellingPrice)}
                </td>
                <td className="px-4 py-3 text-right font-mono-num text-gray-700">
                  {p.wholesalePrice > 0 ? formatBdt(p.wholesalePrice) : '—'}
                </td>
                <td className="px-4 py-3 text-center">
                  <span
                    className={`rounded-lg px-2 py-0.5 font-mono-num font-bold ${
                      p.currentStock <= 0
                        ? 'bg-red-100 text-red-700'
                        : isProductBelowThreshold(p, state.settings)
                          ? 'bg-amber-100 text-amber-800'
                          : 'bg-emerald-100 text-emerald-700'
                    }`}
                  >
                    {p.currentStock}
                  </span>
                </td>
                {canManageProducts && (
                  <td className="px-4 py-3 text-right">
                    <div className="inline-flex items-center gap-1">
                      <button
                        onClick={() => openEdit(p)}
                        className="rounded-lg p-1.5 text-[#1565C0] hover:bg-blue-50"
                        title={t.edit}
                      >
                        <Edit3 className="h-4 w-4" />
                      </button>
                      <button
                        onClick={() => onDeleteProduct(p.uuid)}
                        className="rounded-lg p-1.5 text-red-600 hover:bg-red-50"
                        title={t.delete}
                      >
                        <Trash2 className="h-4 w-4" />
                      </button>
                    </div>
                  </td>
                )}
              </tr>
            ))}
            {filtered.length === 0 && (
              <tr>
                <td
                  colSpan={5 + (canViewProfit ? 1 : 0) + (canManageProducts ? 1 : 0)}
                  className="px-4 py-10 text-center text-gray-500"
                >
                  No products yet.
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
      {filtered.length > visibleProducts.length && (
        <button
          type="button"
          onClick={() => setVisibleLimit((v) => v + 60)}
          className="w-full rounded-xl border border-gray-200 bg-white py-2 text-xs font-bold text-[#1565C0] hover:bg-gray-50"
        >
          +{Math.min(60, filtered.length - visibleProducts.length)} ({filtered.length - visibleProducts.length} more)
        </button>
      )}

      {modalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
          <form
            onSubmit={handleSubmit}
            className="max-h-[90vh] w-full max-w-xl overflow-y-auto rounded-2xl bg-white p-5 shadow-2xl"
          >
            <div className="mb-4 flex items-center justify-between border-b border-gray-100 pb-3">
              <h3 className="text-base font-extrabold text-[#0D2B5C]">
                {form.uuid ? t.edit : t.addProduct}
              </h3>
              <button
                type="button"
                onClick={() => setModalOpen(false)}
                className="rounded-full p-1.5 text-gray-500 hover:bg-gray-100"
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 text-xs">
              <div className="sm:col-span-2">
                <label className="mb-1 block font-semibold text-gray-700">Name *</label>
                <input
                  required
                  value={form.name}
                  onChange={(e) => setForm({ ...form, name: e.target.value })}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2 focus:border-[#1565C0] focus:outline-none"
                />
              </div>
              <div>
                <label className="mb-1 block font-semibold text-gray-700">{t.category}</label>
                <input
                  value={form.category}
                  onChange={(e) => setForm({ ...form, category: e.target.value })}
                  placeholder="Mobile, Charger, Fan..."
                  className="w-full rounded-xl border border-gray-300 px-3 py-2"
                />
              </div>
              <div>
                <label className="mb-1 block font-semibold text-gray-700">{t.brand}</label>
                <input
                  value={form.brand}
                  onChange={(e) => setForm({ ...form, brand: e.target.value })}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2"
                />
              </div>
              <div>
                <label className="mb-1 block font-semibold text-gray-700">{t.sku}</label>
                <input
                  value={form.sku}
                  onChange={(e) => setForm({ ...form, sku: e.target.value })}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2"
                />
              </div>
              <div>
                <label className="mb-1 block font-semibold text-gray-700">{t.barcode}</label>
                <div className="flex gap-1.5">
                  <input
                    value={form.barcode}
                    onChange={(e) => setForm({ ...form, barcode: e.target.value })}
                    className="min-w-0 flex-1 rounded-xl border border-gray-300 px-3 py-2"
                  />
                  <button
                    type="button"
                    onClick={() => setScannerMode('field')}
                    title={t.cameraScan}
                    className="inline-flex shrink-0 items-center justify-center rounded-xl bg-[#0D2B5C] px-3 py-2 text-white hover:bg-[#1565C0]"
                  >
                    <Camera className="h-4 w-4" />
                  </button>
                </div>
              </div>
              {canViewProfit && (
                <div>
                  <label className="mb-1 block font-semibold text-gray-700">{t.purchasePrice}</label>
                  <input
                    type="number"
                    min={0}
                    step="any"
                    value={form.purchasePrice}
                    onChange={(e) => setForm({ ...form, purchasePrice: e.target.value })}
                    className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
                  />
                </div>
              )}
              <div>
                <label className="mb-1 block font-semibold text-gray-700">{t.price}</label>
                <input
                  type="number"
                  min={0}
                  step="any"
                  value={form.sellingPrice}
                  onChange={(e) => setForm({ ...form, sellingPrice: e.target.value })}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
                />
              </div>
              <div>
                <label className="mb-1 block font-semibold text-gray-700">{t.wholesalePrice}</label>
                <input
                  type="number"
                  min={0}
                  step="any"
                  value={form.wholesalePrice}
                  onChange={(e) => setForm({ ...form, wholesalePrice: e.target.value })}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
                />
              </div>
              <div>
                <label className="mb-1 block font-semibold text-gray-700">{t.stock}</label>
                <input
                  type="number"
                  min={0}
                  value={form.currentStock}
                  onChange={(e) => setForm({ ...form, currentStock: e.target.value })}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
                />
              </div>
              <div>
                <label className="mb-1 block font-semibold text-gray-700">{t.minAlert}</label>
                <input
                  type="number"
                  min={0}
                  value={form.minStockAlert}
                  onChange={(e) => setForm({ ...form, minStockAlert: e.target.value })}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
                />
              </div>
              <div>
                <label className="mb-1 block font-semibold text-gray-700">{t.warranty}</label>
                <input
                  value={form.warrantyPeriod}
                  onChange={(e) => setForm({ ...form, warrantyPeriod: e.target.value })}
                  placeholder="6 Months / 1 Year"
                  className="w-full rounded-xl border border-gray-300 px-3 py-2"
                />
              </div>
              <div className="sm:col-span-2">
                <label className="mb-1 block font-semibold text-gray-700">{t.serialImei}</label>
                <input
                  value={form.serialOrImei}
                  onChange={(e) => setForm({ ...form, serialOrImei: e.target.value })}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2"
                />
              </div>
            </div>

            <div className="mt-5 flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setModalOpen(false)}
                className="rounded-xl border border-gray-300 px-4 py-2 text-xs font-bold text-gray-700"
              >
                {t.cancel}
              </button>
              <button
                type="submit"
                className="rounded-xl bg-[#1565C0] px-5 py-2 text-xs font-bold text-white hover:bg-[#0D2B5C]"
              >
                {t.save}
              </button>
            </div>
          </form>
        </div>
      )}

      {scannerMode && (
        <Suspense fallback={null}>
          <LazyBarcodeScannerModal
            title={t.cameraScan}
            t={t}
            continuousDefault={false}
            onDetected={(code) => handleBarcodeCandidatesScanned([code])}
            onCandidatesDetected={(codes) => handleBarcodeCandidatesScanned(codes)}
            onClose={() => setScannerMode(null)}
          />
        </Suspense>
      )}
    </div>
  );
}
