import { useEffect, useRef } from 'react';
import { Languages, Printer, X } from 'lucide-react';
import {
  formatBdt,
  formatDateTime,
  getStrings,
  localizeInvoiceCustomerName,
  localizePaymentMethod,
} from '../i18n/strings';
import { QrCodeSvg } from './QrCodeSvg';
import type { LanguageCode, Sale, ShopSettings } from '../types';

interface Props {
  sale: Sale;
  settings: ShopSettings;
  lang: LanguageCode;
  onChangeInvoiceLanguage?: (lang: LanguageCode) => void;
  onClose: () => void;
}

export function InvoiceModal({
  sale,
  settings,
  lang,
  onChangeInvoiceLanguage,
  onClose,
}: Props) {
  const invoiceLang: LanguageCode = settings.invoiceLanguage ?? lang;
  const invT = getStrings(invoiceLang);
  const customerDisplay = localizeInvoiceCustomerName(sale.customerName, invoiceLang);
  const paymentDisplay = localizePaymentMethod(
    sale.paymentMethod,
    sale.customPaymentMethod,
    invoiceLang
  );
  const hasLogo = Boolean(settings.shopLogoData && settings.shopLogoData.startsWith('data:image/'));
  const hasFbUrl = Boolean(settings.facebookPageUrl && settings.facebookPageUrl.trim());
  const printCleanupRef = useRef<(() => void) | null>(null);

  useEffect(() => {
    return () => {
      printCleanupRef.current?.();
      printCleanupRef.current = null;
    };
  }, []);

  function handlePrint() {
    printCleanupRef.current?.();
    let timerId: number | null = null;
    const cleanup = () => {
      if (timerId !== null) {
        window.clearTimeout(timerId);
        timerId = null;
      }
      document.body.classList.remove('printing-invoice');
      window.removeEventListener('afterprint', cleanup);
      if (printCleanupRef.current === cleanup) {
        printCleanupRef.current = null;
      }
    };
    printCleanupRef.current = cleanup;
    window.addEventListener('afterprint', cleanup);
    document.body.classList.add('printing-invoice');
    window.print();
    timerId = window.setTimeout(cleanup, 1500);
  }

  return (
    <div className="invoice-modal-backdrop fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
      <div className="invoice-modal-card max-h-[90vh] w-full max-w-xl overflow-y-auto rounded-2xl bg-white p-6 shadow-2xl">
        <div className="no-print mb-4 flex flex-wrap items-center justify-between gap-2 border-b border-gray-200 pb-3">
          <h3 className="text-lg font-bold text-[#0D2B5C]">{sale.invoiceNumber}</h3>
          <div className="flex items-center gap-2">
            {onChangeInvoiceLanguage && (
              <div className="inline-flex rounded-xl border border-gray-200 bg-gray-50 p-0.5 text-xs font-bold">
                <button
                  type="button"
                  onClick={() => onChangeInvoiceLanguage('bn')}
                  className={`flex items-center gap-1 rounded-lg px-2.5 py-1 transition ${
                    invoiceLang === 'bn'
                      ? 'bg-[#1565C0] text-white shadow-sm'
                      : 'text-gray-600 hover:text-gray-900'
                  }`}
                >
                  <Languages className="h-3.5 w-3.5" />
                  বাংলা
                </button>
                <button
                  type="button"
                  onClick={() => onChangeInvoiceLanguage('en')}
                  className={`rounded-lg px-2.5 py-1 transition ${
                    invoiceLang === 'en'
                      ? 'bg-[#1565C0] text-white shadow-sm'
                      : 'text-gray-600 hover:text-gray-900'
                  }`}
                >
                  English
                </button>
              </div>
            )}
            <button
              type="button"
              onClick={handlePrint}
              className="flex items-center gap-1.5 rounded-xl bg-[#1565C0] px-4 py-2 text-sm font-semibold text-white hover:bg-[#0D2B5C]"
            >
              <Printer className="h-4 w-4" />
              {invoiceLang === 'bn' ? 'প্রিন্ট' : 'Print'}
            </button>
            <button
              type="button"
              onClick={onClose}
              className="rounded-full p-2 text-gray-500 hover:bg-gray-100"
              aria-label="Close"
            >
              <X className="h-5 w-5" />
            </button>
          </div>
        </div>

        <div id="mr-invoice-printable" className="relative overflow-hidden rounded-xl bg-white text-sm">
          <div className="relative z-10 space-y-4">
            {/* 3-Column Header: Left = Logo, Center = Shop Details, Right = Facebook Page QR */}
            <div className="grid grid-cols-[72px_1fr_72px] items-center gap-3 border-b-2 border-[#FFC400] pb-3">
              <div className="flex h-[72px] w-[72px] items-center justify-center">
                {hasLogo && (
                  <img
                    src={settings.shopLogoData}
                    alt={settings.shopName}
                    className="max-h-[68px] max-w-[68px] rounded-xl object-contain"
                  />
                )}
              </div>

              <div className="text-center min-w-0">
                <h2 className="text-xl font-extrabold text-[#0D2B5C] leading-tight break-words">
                  {settings.shopName}
                </h2>
                {settings.shopAddress && (
                  <p className="mt-0.5 text-xs text-gray-600 break-words">{settings.shopAddress}</p>
                )}
                {settings.shopPhone && (
                  <p className="text-xs text-gray-600">
                    {invoiceLang === 'bn' ? 'ফোন' : 'Tel'}: {settings.shopPhone}
                  </p>
                )}
              </div>

              <div className="flex flex-col items-center justify-center">
                {hasFbUrl && (
                  <>
                    <div className="rounded-lg border border-gray-200 bg-white p-1 shadow-xs">
                      <QrCodeSvg value={settings.facebookPageUrl} size={56} />
                    </div>
                    <span className="mt-0.5 text-center text-[9px] font-bold leading-tight text-[#0D2B5C]">
                      {invT.facebookPageQrLabel}
                    </span>
                  </>
                )}
              </div>
            </div>

            {/* Body with centered Shop Logo Watermark clearly visible behind line items & totals */}
            <div className="relative space-y-4">
              {hasLogo && (
                <div className="pointer-events-none absolute inset-0 z-0 flex items-center justify-center">
                  <img
                    src={settings.shopLogoData}
                    alt=""
                    aria-hidden="true"
                    className="max-h-64 max-w-64 sm:max-h-72 sm:max-w-72 object-contain opacity-[0.20] print:opacity-[0.22] select-none"
                  />
                </div>
              )}

              <div className="relative z-10 space-y-4">
                <div className="flex justify-between gap-3 text-xs text-gray-600">
                  <div>
                    <p className="font-semibold text-gray-900">{customerDisplay}</p>
                    {sale.customerPhone && <p>{sale.customerPhone}</p>}
                  </div>
                  <div className="text-right">
                    <p className="font-mono-num font-semibold text-gray-900">{sale.invoiceNumber}</p>
                    <p>{formatDateTime(sale.saleDate, invoiceLang)}</p>
                  </div>
                </div>

                <table className="w-full border-collapse text-xs">
                  <thead>
                    <tr className="border-y border-gray-300 bg-gray-50/75 text-left text-[#0D2B5C]">
                      <th className="py-2 pr-2">{invT.invoiceItemHeader}</th>
                      <th className="py-2 text-center">{invT.invoiceQtyHeader}</th>
                      <th className="py-2 text-right">{invT.invoicePriceHeader}</th>
                      <th className="py-2 text-right">{invT.invoiceTotalHeader}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {sale.items.map((item) => (
                      <tr key={item.uuid} className="border-b border-gray-200/70">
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
                    <span className="text-gray-600">{invT.invoiceSubtotalLabel}</span>
                    <span className="font-mono-num">{formatBdt(sale.subtotal)}</span>
                  </div>
                  {sale.discountAmount > 0 && (
                    <div className="flex justify-between text-emerald-700">
                      <span>{invT.invoiceDiscountLabel}</span>
                      <span className="font-mono-num">-{formatBdt(sale.discountAmount)}</span>
                    </div>
                  )}
                  <div className="flex justify-between text-base font-bold text-[#0D2B5C]">
                    <span>{invT.invoiceGrandTotalLabel}</span>
                    <span className="font-mono-num">{formatBdt(sale.grandTotal)}</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-gray-600">
                      {invT.invoicePaidLabel} ({paymentDisplay})
                    </span>
                    <span className="font-mono-num font-semibold text-emerald-700">
                      {formatBdt(sale.paidAmount)}
                    </span>
                  </div>
                  {sale.dueAmount > 0 && (
                    <div className="flex justify-between font-semibold text-amber-700">
                      <span>{invT.invoiceDueLabel}</span>
                      <span className="font-mono-num">{formatBdt(sale.dueAmount)}</span>
                    </div>
                  )}
                </div>

                <p className="pt-2 text-center text-[11px] font-medium text-gray-500">
                  {invT.thankYouInvoiceMsg}
                </p>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
