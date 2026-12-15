import { useMemo, useState } from 'react';
import {
  Calendar,
  ClipboardCheck,
  CloudUpload,
  FileDown,
  HardDrive,
  PackageCheck,
} from 'lucide-react';
import { formatBdt, formatDate, type WebStrings } from '../i18n/strings';
import {
  computeAuditReport,
  formatPeriodDateInput,
  getLastOneMonthRange,
  parseEndOfDayInput,
  parseStartOfDayInput,
} from '../utils/auditCalculations';
import { downloadPdfBytes, generateAuditReportPdfBytes } from '../utils/pdfExportWeb';
import type { ShopAccount, ShopState } from '../types';
import { hasPermission } from '../utils/rolePermissions';

interface Props {
  state: ShopState;
  currentAccount: ShopAccount | null;
  t: WebStrings;
  driveSyncing: boolean;
  isOnline: boolean;
  onSyncMonthlyDriveNow: (
    promptConsentIfMissing?: boolean
  ) => Promise<{ ok: boolean; uploaded: number; error?: string }>;
}

export function AuditPage({
  state,
  currentAccount,
  t,
  driveSyncing,
  isOnline,
  onSyncMonthlyDriveNow,
}: Props) {
  const canViewReports = hasPermission(currentAccount, 'VIEW_REPORTS');
  const initialRange = useMemo(() => getLastOneMonthRange(), []);
  const [rangeMode, setRangeMode] = useState<'last30' | 'custom'>('last30');
  const [fromDate, setFromDate] = useState(() => formatPeriodDateInput(initialRange.startMs));
  const [toDate, setToDate] = useState(() => formatPeriodDateInput(initialRange.endMs));
  const [actionMsg, setActionMsg] = useState<{ ok: boolean; text: string } | null>(null);

  const { startMs, endMs } = useMemo(() => {
    if (rangeMode === 'last30') {
      return getLastOneMonthRange();
    }
    const rawStart = parseStartOfDayInput(fromDate);
    const rawEnd = parseEndOfDayInput(toDate);
    return rawStart <= rawEnd
      ? { startMs: rawStart, endMs: rawEnd }
      : { startMs: rawEnd, endMs: rawStart };
  }, [rangeMode, fromDate, toDate]);

  const report = useMemo(
    () =>
      computeAuditReport({
        products: state.products,
        sales: state.sales,
        stockMovements: state.stockMovements,
        expenses: state.expenses,
        startMs,
        endMs,
      }),
    [state.products, state.sales, state.stockMovements, state.expenses, startMs, endMs]
  );

  function handleDownloadPdf() {
    try {
      const pdfBytes = generateAuditReportPdfBytes({
        report,
        shopName: state.settings.shopName,
        shopPhone: state.settings.shopPhone,
        shopAddress: state.settings.shopAddress,
        language: state.settings.language,
      });
      const fileLabel =
        rangeMode === 'last30'
          ? `MR_Shop_Audit_Last_30_Days_${formatPeriodDateInput(Date.now())}.pdf`
          : `MR_Shop_Audit_${fromDate}_to_${toDate}.pdf`;
      downloadPdfBytes(fileLabel, pdfBytes);
      setActionMsg({
        ok: true,
        text: `${t.auditDownloadPdfBtn}: ${fileLabel}`,
      });
    } catch (err) {
      setActionMsg({
        ok: false,
        text: err instanceof Error ? err.message : 'PDF export failed',
      });
    }
  }

  async function handleDriveSync() {
    setActionMsg(null);
    const res = await onSyncMonthlyDriveNow(true);
    if (!res.ok) {
      setActionMsg({ ok: false, text: res.error || 'Google Drive upload failed' });
      return;
    }
    setActionMsg({
      ok: true,
      text:
        res.uploaded > 0
          ? state.settings.language === 'bn'
            ? `${res.uploaded}টি মাসিক অডিট PDF Google Drive (Reports) ফোল্ডারে সেভ হয়েছে।`
            : `Uploaded ${res.uploaded} monthly Audit PDF(s) to Google Drive > Reports.`
          : state.settings.language === 'bn'
            ? 'পূর্ববর্তী সম্পন্ন মাসগুলোর রিপোর্ট ইতোমধ্যে Google Drive-এ সংরক্ষিত আছে।'
            : 'All completed monthly Audit reports are already synced to Google Drive.',
    });
  }

  if (!canViewReports) {
    return (
      <div className="rounded-2xl border border-amber-300 bg-amber-50 p-5 text-xs font-bold text-amber-900">
        {t.permissionRestrictedNotice}
      </div>
    );
  }

  return (
    <div className="space-y-5">
      {/* Header & Actions */}
      <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-xs space-y-4">
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <div className="flex h-10 w-10 items-center justify-center rounded-2xl bg-[#DCE8FF] text-[#1565C0]">
              <ClipboardCheck className="h-5 w-5" />
            </div>
            <div>
              <h2 className="text-base font-extrabold text-[#0D2B5C]">{t.auditReportTitle}</h2>
              <p className="text-xs text-gray-500">{t.auditSubtitle}</p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={handleDownloadPdf}
              data-testid="audit-download-pdf-btn"
              className="inline-flex items-center gap-1.5 rounded-xl bg-[#FFC400] px-3.5 py-2 text-xs font-extrabold text-[#0D2B5C] shadow-xs hover:bg-[#E5AE00]"
            >
              <FileDown className="h-4 w-4" />
              <span>{t.auditDownloadPdfBtn}</span>
            </button>

            <button
              type="button"
              disabled={driveSyncing || !isOnline}
              onClick={() => void handleDriveSync()}
              data-testid="audit-upload-drive-btn"
              className="inline-flex items-center gap-1.5 rounded-xl bg-[#1565C0] px-3.5 py-2 text-xs font-extrabold text-white shadow-xs hover:bg-[#0D2B5C] disabled:opacity-50"
            >
              <CloudUpload className="h-4 w-4" />
              <span>{driveSyncing ? '...' : t.auditUploadDriveBtn}</span>
            </button>
          </div>
        </div>

        {/* Date Filter Controls */}
        <div className="flex flex-wrap items-center gap-2 border-t border-gray-100 pt-3 text-xs">
          <button
            type="button"
            onClick={() => setRangeMode('last30')}
            data-testid="audit-filter-last30"
            className={`rounded-xl px-3.5 py-2 font-extrabold transition ${
              rangeMode === 'last30'
                ? 'bg-[#0D2B5C] text-white shadow-xs'
                : 'bg-gray-100 text-gray-700 hover:bg-gray-200'
            }`}
          >
            {t.auditLast30DaysLabel}
          </button>

          <button
            type="button"
            onClick={() => setRangeMode('custom')}
            data-testid="audit-filter-custom"
            className={`inline-flex items-center gap-1.5 rounded-xl px-3.5 py-2 font-extrabold transition ${
              rangeMode === 'custom'
                ? 'bg-[#0D2B5C] text-white shadow-xs'
                : 'bg-gray-100 text-gray-700 hover:bg-gray-200'
            }`}
          >
            <Calendar className="h-3.5 w-3.5" />
            <span>{t.auditCustomRangeLabel}</span>
          </button>

          {rangeMode === 'custom' && (
            <div className="flex flex-wrap items-center gap-2 ml-1">
              <label className="flex items-center gap-1.5 font-semibold text-gray-600">
                <span>{t.auditFromDateLabel}:</span>
                <input
                  type="date"
                  value={fromDate}
                  onChange={(e) => setFromDate(e.target.value)}
                  className="rounded-xl border border-gray-300 bg-white px-2.5 py-1.5 text-xs font-bold text-[#0D2B5C]"
                />
              </label>
              <label className="flex items-center gap-1.5 font-semibold text-gray-600">
                <span>{t.auditToDateLabel}:</span>
                <input
                  type="date"
                  value={toDate}
                  onChange={(e) => setToDate(e.target.value)}
                  className="rounded-xl border border-gray-300 bg-white px-2.5 py-1.5 text-xs font-bold text-[#0D2B5C]"
                />
              </label>
            </div>
          )}

          <span className="ml-auto font-mono-num text-[11px] font-semibold text-gray-500">
            {formatDate(startMs, state.settings.language)} —{' '}
            {formatDate(endMs, state.settings.language)}
          </span>
        </div>

        <div className="flex items-center gap-2 rounded-xl bg-blue-50/70 px-3 py-2 text-[11px] font-semibold text-[#0D2B5C]">
          <HardDrive className="h-3.5 w-3.5 shrink-0 text-[#1565C0]" />
          <span>{t.auditDriveFolderHint}</span>
        </div>

        {actionMsg && (
          <div
            className={`rounded-xl px-3.5 py-2 text-xs font-bold ${
              actionMsg.ok ? 'bg-emerald-50 text-emerald-800' : 'bg-red-50 text-[#E02424]'
            }`}
          >
            {actionMsg.text}
          </div>
        )}
      </div>

      {/* Period Summary Cards */}
      <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 lg:grid-cols-5">
        <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-xs">
          <p className="text-[11px] font-bold text-gray-500">
            {t.auditTotalSalesLabel} ({report.salesCount})
          </p>
          <p className="mt-1 font-mono-num text-lg font-extrabold text-[#1565C0]">
            {formatBdt(report.totalSales)}
          </p>
        </div>

        <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-xs">
          <p className="text-[11px] font-bold text-gray-500">{t.auditTotalPurchaseLabel}</p>
          <p className="mt-1 font-mono-num text-lg font-extrabold text-teal-700">
            {formatBdt(report.totalPurchases)}
          </p>
        </div>

        <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-xs">
          <p className="text-[11px] font-bold text-gray-500">{t.auditGrossProfitLabel}</p>
          <p className="mt-1 font-mono-num text-lg font-extrabold text-emerald-700">
            {formatBdt(report.grossProfit)}
          </p>
        </div>

        <div className="rounded-2xl border border-gray-200 bg-white p-4 shadow-xs">
          <p className="text-[11px] font-bold text-gray-500">{t.navExpenses}</p>
          <p className="mt-1 font-mono-num text-lg font-extrabold text-[#E02424]">
            {formatBdt(report.totalExpenses)}
          </p>
        </div>

        <div className="col-span-2 sm:col-span-1 rounded-2xl border border-gray-200 bg-white p-4 shadow-xs">
          <p className="text-[11px] font-bold text-gray-500">{t.auditNetProfitLabel}</p>
          <p
            className={`mt-1 font-mono-num text-lg font-extrabold ${
              report.netProfit >= 0 ? 'text-emerald-700' : 'text-[#E02424]'
            }`}
          >
            {formatBdt(report.netProfit)}
          </p>
        </div>
      </div>

      {/* In-Stock Products 3-Column Valuation Table */}
      <div className="rounded-2xl border border-gray-200 bg-white shadow-xs overflow-hidden">
        <div className="flex items-center justify-between border-b border-gray-100 px-5 py-3.5">
          <div className="flex items-center gap-2">
            <PackageCheck className="h-4 w-4 text-[#1565C0]" />
            <h3 className="text-sm font-extrabold text-[#0D2B5C]">{t.auditStockedTableTitle}</h3>
          </div>
          <span className="rounded-full bg-[#DCE8FF] px-2.5 py-0.5 font-mono-num text-[11px] font-extrabold text-[#1565C0]">
            {report.stockedRows.length} items • {report.totalStockUnits} pcs
          </span>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="bg-[#0D2B5C] text-white">
              <tr>
                <th className="px-4 py-3 font-bold">{t.auditColProductQty}</th>
                <th className="px-4 py-3 text-right font-bold">{t.auditColPurchasePrice}</th>
                <th className="px-4 py-3 text-right font-bold">{t.auditColTotalValue}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-gray-100">
              {report.stockedRows.length === 0 ? (
                <tr>
                  <td colSpan={3} className="px-4 py-8 text-center text-gray-500">
                    {t.auditNoStockMsg}
                  </td>
                </tr>
              ) : (
                report.stockedRows.map((row, idx) => (
                  <tr key={row.productUuid} className={idx % 2 === 0 ? 'bg-white' : 'bg-gray-50/70'}>
                    <td className="px-4 py-2.5">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-bold text-[#0D2B5C]">
                          {idx + 1}. {row.productName}
                        </span>
                        <span className="rounded-md bg-emerald-100 px-2 py-0.5 font-mono-num text-[11px] font-extrabold text-emerald-800">
                          ×{row.stockedQty}
                        </span>
                        {row.sku && (
                          <span className="font-mono-num text-[10px] text-gray-400">
                            {row.sku}
                          </span>
                        )}
                      </div>
                    </td>
                    <td className="px-4 py-2.5 text-right font-mono-num font-semibold text-gray-700">
                      {formatBdt(row.purchasePrice)}
                    </td>
                    <td className="px-4 py-2.5 text-right font-mono-num font-extrabold text-[#0D2B5C]">
                      {formatBdt(row.linePurchaseTotal)}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
            <tfoot>
              <tr className="border-t-2 border-amber-400 bg-amber-50">
                <td colSpan={2} className="px-4 py-3 text-sm font-extrabold text-amber-950">
                  {t.auditTotalStockValueRow} ({report.totalStockUnits} pcs)
                </td>
                <td className="px-4 py-3 text-right font-mono-num text-sm font-extrabold text-amber-950">
                  {formatBdt(report.totalStockPurchaseValue)}
                </td>
              </tr>
            </tfoot>
          </table>
        </div>
      </div>
    </div>
  );
}
