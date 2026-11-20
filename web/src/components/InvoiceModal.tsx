import { Printer, X } from 'lucide-react';
import { formatBdt, formatDateTime } from '../i18n/strings';
import type { LanguageCode, Sale, ShopSettings } from '../types';

interface Props {
  sale: Sale;
  settings: ShopSettings;
  lang: LanguageCode;
  onClose: () => void;
}

export function InvoiceModal({ sale, settings, lang, onClose }: Props) {
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
      <div className="max-h-[90vh] w-full max-w-lg overflow-y-auto rounded-2xl bg-white p-6 shadow-2xl">
        <div className="no-print mb-4 flex items-center justify-between border-b border-gray-200 pb-3">
          <h3 className="text-lg font-bold text-[#0D2B5C]">{sale.invoiceNumber}</h3>
          <div className="flex items-center gap-2">
            <button
              onClick={() => window.print()}
              className="flex items-center gap-1.5 rounded-xl bg-[#1565C0] px-4 py-2 text-sm font-semibold text-white hover:bg-[#0D2B5C]"
            >
              <Printer className="h-4 w-4" />
              {lang === 'bn' ? 'প্রিন্ট' : 'Print'}
            </button>
            <button
              onClick={onClose}
              className="rounded-full p-2 text-gray-500 hover:bg-gray-100"
              aria-label="Close"
            >
              <X className="h-5 w-5" />
            </button>
          </div>
        </div>

        <div className="space-y-4 text-sm">
          <div className="border-b-2 border-[#FFC400] pb-3 text-center">
            <h2 className="text-xl font-extrabold text-[#0D2B5C]">{settings.shopName}</h2>
            {settings.shopAddress && <p className="text-xs text-gray-600">{settings.shopAddress}</p>}
            {settings.shopPhone && <p className="text-xs text-gray-600">Tel: {settings.shopPhone}</p>}
          </div>

          <div className="flex justify-between text-xs text-gray-600">
            <div>
              <p className="font-semibold text-gray-900">{sale.customerName}</p>
              {sale.customerPhone && <p>{sale.customerPhone}</p>}
            </div>
            <div className="text-right">
              <p className="font-mono-num font-semibold text-gray-900">{sale.invoiceNumber}</p>
              <p>{formatDateTime(sale.saleDate, lang)}</p>
            </div>
          </div>

          <table className="w-full border-collapse text-xs">
            <thead>
              <tr className="border-y border-gray-300 bg-gray-50 text-left">
                <th className="py-2 pr-2">Item</th>
                <th className="py-2 text-center">Qty</th>
                <th className="py-2 text-right">Price</th>
                <th className="py-2 text-right">Total</th>
              </tr>
            </thead>
            <tbody>
              {sale.items.map((item) => (
                <tr key={item.uuid} className="border-b border-gray-100">
                  <td className="py-2 pr-2">
                    <div className="font-medium text-gray-900">{item.productName}</div>
                    {(item.warrantyPeriod || item.serialOrImei) && (
                      <div className="text-[11px] text-gray-500">
                        {[item.warrantyPeriod, item.serialOrImei].filter(Boolean).join(' • ')}
                      </div>
                    )}
                  </td>
                  <td className="py-2 text-center font-mono-num">{item.quantity}</td>
                  <td className="py-2 text-right font-mono-num">{formatBdt(item.unitPrice)}</td>
                  <td className="py-2 text-right font-mono-num font-semibold">
                    {formatBdt(item.lineTotal)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>

          <div className="space-y-1 border-t border-gray-300 pt-3 text-xs">
            <div className="flex justify-between">
              <span className="text-gray-600">Subtotal</span>
              <span className="font-mono-num">{formatBdt(sale.subtotal)}</span>
            </div>
            {sale.discountAmount > 0 && (
              <div className="flex justify-between text-emerald-700">
                <span>Discount</span>
                <span className="font-mono-num">-{formatBdt(sale.discountAmount)}</span>
              </div>
            )}
            <div className="flex justify-between text-base font-bold text-[#0D2B5C]">
              <span>Grand Total</span>
              <span className="font-mono-num">{formatBdt(sale.grandTotal)}</span>
            </div>
            <div className="flex justify-between">
              <span className="text-gray-600">Paid ({sale.customPaymentMethod || sale.paymentMethod})</span>
              <span className="font-mono-num font-semibold text-emerald-700">
                {formatBdt(sale.paidAmount)}
              </span>
            </div>
            {sale.dueAmount > 0 && (
              <div className="flex justify-between font-semibold text-amber-700">
                <span>Due</span>
                <span className="font-mono-num">{formatBdt(sale.dueAmount)}</span>
              </div>
            )}
          </div>

          <p className="pt-2 text-center text-[11px] text-gray-500">
            {lang === 'bn' ? 'MR Shop থেকে কেনাকাটার জন্য ধন্যবাদ!' : 'Thank you for shopping with MR Shop!'}
          </p>
        </div>
      </div>
    </div>
  );
}
