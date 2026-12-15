import type { AuditReportData } from './auditCalculations.ts';
import type { LanguageCode } from '../types.ts';

export interface JpegPdfPageInput {
  jpegBytes: Uint8Array;
  widthPx: number;
  heightPx: number;
}

function asciiBytes(text: string): Uint8Array {
  const out = new Uint8Array(text.length);
  for (let i = 0; i < text.length; i++) {
    out[i] = text.charCodeAt(i) & 0x7f;
  }
  return out;
}

function concatUint8Arrays(chunks: Uint8Array[]): Uint8Array {
  const total = chunks.reduce((s, c) => s + c.length, 0);
  const out = new Uint8Array(total);
  let offset = 0;
  for (const chunk of chunks) {
    out.set(chunk, offset);
    offset += chunk.length;
  }
  return out;
}

/**
 * Pure standards-compliant PDF 1.4 builder wrapping one JPEG DCTDecode XObject per A4 page
 * (595 x 842 pt). Works identically in browser and Node without third-party dependencies,
 * and preserves full Bangla + English typography via canvas rasterization.
 */
export function buildPdfFromJpegPages(pages: JpegPdfPageInput[]): Uint8Array {
  if (pages.length === 0) {
    throw new Error('At least one page is required to build a PDF');
  }

  const pageWidthPt = 595;
  const pageHeightPt = 842;

  // Object allocation:
  // 1 = Catalog
  // 2 = Pages
  // For each page i (0..n-1):
  //   pageObj = 3 + i*3
  //   contentObj = 4 + i*3
  //   imageObj = 5 + i*3
  const pageObjIds = pages.map((_, i) => 3 + i * 3);
  const parts: Uint8Array[] = [];
  const offsets: number[] = [0]; // index 1-based by object number
  let cursor = 0;

  const pushBytes = (bytes: Uint8Array) => {
    parts.push(bytes);
    cursor += bytes.length;
  };
  const pushAscii = (str: string) => pushBytes(asciiBytes(str));

  pushAscii('%PDF-1.4\n%\xFF\xFF\xFF\xFF\n');
  // Fix header binary comment cleanly with actual bytes > 127
  parts[0] = new Uint8Array([
    0x25, 0x50, 0x44, 0x46, 0x2d, 0x31, 0x2e, 0x34, 0x0a,
    0x25, 0xe2, 0xe3, 0xcf, 0xd3, 0x0a,
  ]);
  cursor = parts[0].length;

  const beginObj = (id: number) => {
    offsets[id] = cursor;
    pushAscii(`${id} 0 obj\n`);
  };
  const endObj = () => {
    pushAscii('\nendobj\n');
  };

  // 1: Catalog
  beginObj(1);
  pushAscii('<< /Type /Catalog /Pages 2 0 R >>');
  endObj();

  // 2: Pages
  beginObj(2);
  pushAscii(
    `<< /Type /Pages /Kids [${pageObjIds.map((id) => `${id} 0 R`).join(' ')}] /Count ${pages.length} >>`
  );
  endObj();

  pages.forEach((p, i) => {
    const pageId = 3 + i * 3;
    const contentId = 4 + i * 3;
    const imgId = 5 + i * 3;

    beginObj(pageId);
    pushAscii(
      `<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${pageWidthPt} ${pageHeightPt}] /Resources << /XObject << /Im0 ${imgId} 0 R >> >> /Contents ${contentId} 0 R >>`
    );
    endObj();

    const drawCmd = `q\n${pageWidthPt} 0 0 ${pageHeightPt} 0 0 cm\n/Im0 Do\nQ\n`;
    beginObj(contentId);
    pushAscii(`<< /Length ${drawCmd.length} >>\nstream\n${drawCmd}endstream`);
    endObj();

    beginObj(imgId);
    pushAscii(
      `<< /Type /XObject /Subtype /Image /Width ${Math.max(1, Math.round(p.widthPx))} /Height ${Math.max(1, Math.round(p.heightPx))} /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length ${p.jpegBytes.length} >>\nstream\n`
    );
    pushBytes(p.jpegBytes);
    pushAscii('\nendstream');
    endObj();
  });

  const xrefOffset = cursor;
  const totalObjects = 2 + pages.length * 3;
  pushAscii(`xref\n0 ${totalObjects + 1}\n`);
  pushAscii('0000000000 65535 f \n');
  for (let id = 1; id <= totalObjects; id++) {
    const off = String(offsets[id] ?? 0).padStart(10, '0');
    pushAscii(`${off} 00000 n \n`);
  }
  pushAscii(
    `trailer\n<< /Size ${totalObjects + 1} /Root 1 0 R >>\nstartxref\n${xrefOffset}\n%%EOF\n`
  );

  return concatUint8Arrays(parts);
}

function dataUrlToUint8Array(dataUrl: string): Uint8Array {
  const base64 = dataUrl.split(',')[1] ?? '';
  const bin = atob(base64);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) {
    bytes[i] = bin.charCodeAt(i);
  }
  return bytes;
}

function formatMoneyBdt(val: number): string {
  const num = Number.isFinite(val) ? val : 0;
  return `৳${num.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })}`;
}

function formatShortDate(ms: number): string {
  return new Date(ms).toLocaleDateString('en-GB', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
  });
}

/**
 * Renders the complete Audit Report (Summary Cards + Stocked Items 3-column table + Bottom Total)
 * across one or more A4 canvas pages and compiles them into valid %PDF-1.4 bytes.
 */
export function generateAuditReportPdfBytes(params: {
  report: AuditReportData;
  shopName: string;
  shopPhone?: string;
  shopAddress?: string;
  language: LanguageCode;
}): Uint8Array {
  if (typeof document === 'undefined') {
    throw new Error('Canvas PDF rendering requires a DOM environment');
  }

  const { report, shopName, shopPhone, shopAddress, language } = params;
  const isBn = language === 'bn';

  // High-resolution A4 (~150 DPI): 1190 x 1684 px
  const W = 1190;
  const H = 1684;
  const marginX = 64;
  const contentW = W - marginX * 2;
  const bottomLimitY = H - 84;
  const fontStack =
    '"Noto Sans Bengali", "Hind Siliguri", "Kalpurush", "Nirmala UI", system-ui, -apple-system, "Segoe UI", sans-serif';

  const pages: JpegPdfPageInput[] = [];
  let canvas = document.createElement('canvas');
  canvas.width = W;
  canvas.height = H;
  let ctx = canvas.getContext('2d')!;
  let pageNumber = 1;

  const initPage = () => {
    canvas = document.createElement('canvas');
    canvas.width = W;
    canvas.height = H;
    ctx = canvas.getContext('2d')!;
    ctx.fillStyle = '#FFFFFF';
    ctx.fillRect(0, 0, W, H);
  };

  const finalizePage = () => {
    ctx.fillStyle = '#6B7280';
    ctx.font = `500 18px ${fontStack}`;
    ctx.textAlign = 'left';
    ctx.fillText(
      `MR Shop Audit Report • ${formatShortDate(Date.now())}`,
      marginX,
      H - 36
    );
    ctx.textAlign = 'right';
    ctx.fillText(`Page ${pageNumber}`, W - marginX, H - 36);
    ctx.textAlign = 'left';

    const jpegDataUrl = canvas.toDataURL('image/jpeg', 0.9);
    pages.push({
      jpegBytes: dataUrlToUint8Array(jpegDataUrl),
      widthPx: W,
      heightPx: H,
    });
    pageNumber++;
  };

  initPage();
  let y = 58;

  // Header Banner
  ctx.fillStyle = '#0D2B5C';
  ctx.fillRect(marginX, y, contentW, 118);
  ctx.fillStyle = '#FFC400';
  ctx.fillRect(marginX, y + 110, contentW, 8);

  ctx.fillStyle = '#FFFFFF';
  ctx.font = `800 32px ${fontStack}`;
  ctx.fillText(shopName || 'MR Shop Electronics', marginX + 24, y + 46);

  ctx.fillStyle = '#E5E7EB';
  ctx.font = `600 20px ${fontStack}`;
  const subLine = [shopAddress, shopPhone].filter(Boolean).join(' • ') || 'Audit & Stock Valuation Report';
  ctx.fillText(subLine, marginX + 24, y + 80);

  ctx.textAlign = 'right';
  ctx.fillStyle = '#FFC400';
  ctx.font = `800 24px ${fontStack}`;
  ctx.fillText(isBn ? 'অডিট ও স্টক মূল্যায়ন রিপোর্ট' : 'AUDIT & STOCK REPORT', W - marginX - 24, y + 46);
  ctx.fillStyle = '#FFFFFF';
  ctx.font = `600 19px ${fontStack}`;
  ctx.fillText(
    `${formatShortDate(report.startMs)} - ${formatShortDate(report.endMs)}`,
    W - marginX - 24,
    y + 80
  );
  ctx.textAlign = 'left';
  y += 144;

  // Financial Summary Grid (5 cards in 2 rows)
  const cards: Array<{ label: string; value: string; accent: string; bg: string }> = [
    {
      label: isBn ? `মোট বিক্রি (${report.salesCount})` : `Total Sales (${report.salesCount})`,
      value: formatMoneyBdt(report.totalSales),
      accent: '#1565C0',
      bg: '#EFF6FF',
    },
    {
      label: isBn ? 'মোট ক্রয় / স্টক-ইন' : 'Total Purchases',
      value: formatMoneyBdt(report.totalPurchases),
      accent: '#0F766E',
      bg: '#F0FDFA',
    },
    {
      label: isBn ? 'মোট লাভ (গ্রস)' : 'Gross Profit',
      value: formatMoneyBdt(report.grossProfit),
      accent: '#15803D',
      bg: '#F0FDF4',
    },
    {
      label: isBn ? 'মোট খরচ' : 'Total Expenses',
      value: formatMoneyBdt(report.totalExpenses),
      accent: '#B91C1C',
      bg: '#FEF2F2',
    },
    {
      label: isBn ? 'নিট লাভ' : 'Net Profit',
      value: formatMoneyBdt(report.netProfit),
      accent: report.netProfit >= 0 ? '#15803D' : '#B91C1C',
      bg: '#F8FAFC',
    },
  ];

  const cardGap = 14;
  const colW3 = (contentW - cardGap * 2) / 3;
  for (let idx = 0; idx < 3; idx++) {
    const c = cards[idx];
    const cx = marginX + idx * (colW3 + cardGap);
    ctx.fillStyle = c.bg;
    ctx.fillRect(cx, y, colW3, 76);
    ctx.fillStyle = c.accent;
    ctx.fillRect(cx, y, 6, 76);
    ctx.font = `600 18px ${fontStack}`;
    ctx.fillStyle = '#4B5563';
    ctx.fillText(c.label, cx + 18, y + 28);
    ctx.font = `800 26px ${fontStack}`;
    ctx.fillStyle = '#111827';
    ctx.fillText(c.value, cx + 18, y + 60);
  }
  y += 90;

  const colW2 = (contentW - cardGap) / 2;
  for (let idx = 3; idx < 5; idx++) {
    const c = cards[idx];
    const cx = marginX + (idx - 3) * (colW2 + cardGap);
    ctx.fillStyle = c.bg;
    ctx.fillRect(cx, y, colW2, 76);
    ctx.fillStyle = c.accent;
    ctx.fillRect(cx, y, 6, 76);
    ctx.font = `600 18px ${fontStack}`;
    ctx.fillStyle = '#4B5563';
    ctx.fillText(c.label, cx + 18, y + 28);
    ctx.font = `800 26px ${fontStack}`;
    ctx.fillStyle = c.accent;
    ctx.fillText(c.value, cx + 18, y + 60);
  }
  y += 102;

  // Section Title
  ctx.fillStyle = '#0D2B5C';
  ctx.font = `800 24px ${fontStack}`;
  ctx.fillText(
    isBn
      ? `স্টককৃত পণ্যের তালিকা ও ক্রয়মূল্য (${report.stockedRows.length} টি পণ্য)`
      : `In-Stock Product Inventory Valuation (${report.stockedRows.length} items)`,
    marginX,
    y
  );
  y += 18;

  const col1W = Math.round(contentW * 0.48);
  const col2W = Math.round(contentW * 0.24);

  const drawTableHeader = (topY: number): number => {
    ctx.fillStyle = '#0D2B5C';
    ctx.fillRect(marginX, topY, contentW, 44);
    ctx.fillStyle = '#FFFFFF';
    ctx.font = `700 19px ${fontStack}`;
    ctx.textAlign = 'left';
    ctx.fillText(isBn ? 'স্টক পণ্য ও পরিমাণ' : 'Product & Stock Qty', marginX + 16, topY + 29);
    ctx.textAlign = 'right';
    ctx.fillText(isBn ? 'ক্রয়মূল্য (প্রতি পিস)' : 'Unit Purchase Price', marginX + col1W + col2W - 14, topY + 29);
    ctx.fillText(isBn ? 'মোট ক্রয়মূল্য (গুণফল)' : 'Line Total', marginX + contentW - 16, topY + 29);
    ctx.textAlign = 'left';
    return topY + 44;
  };

  y = drawTableHeader(y);
  const rowH = 52;

  if (report.stockedRows.length === 0) {
    ctx.fillStyle = '#F9FAFB';
    ctx.fillRect(marginX, y, contentW, 64);
    ctx.fillStyle = '#6B7280';
    ctx.font = `600 20px ${fontStack}`;
    ctx.fillText(
      isBn ? 'বর্তমানে স্টকে কোনো পণ্য নেই' : 'No products currently in stock',
      marginX + 20,
      y + 40
    );
    y += 64;
  } else {
    report.stockedRows.forEach((row, index) => {
      if (y + rowH + 64 > bottomLimitY) {
        finalizePage();
        initPage();
        y = 58;
        y = drawTableHeader(y);
      }

      ctx.fillStyle = index % 2 === 0 ? '#FFFFFF' : '#F8FAFC';
      ctx.fillRect(marginX, y, contentW, rowH);
      ctx.strokeStyle = '#E5E7EB';
      ctx.lineWidth = 1;
      ctx.strokeRect(marginX, y, contentW, rowH);

      const safeName = row.productName.length > 36 ? `${row.productName.slice(0, 35)}…` : row.productName;
      ctx.fillStyle = '#111827';
      ctx.font = `700 19px ${fontStack}`;
      ctx.textAlign = 'left';
      ctx.fillText(`${index + 1}. ${safeName}`, marginX + 14, y + 23);

      ctx.fillStyle = '#4B5563';
      ctx.font = `500 16px ${fontStack}`;
      ctx.fillText(
        `${isBn ? 'পরিমাণ' : 'Qty'}: ${row.stockedQty}${row.sku ? ` • SKU: ${row.sku}` : ''}`,
        marginX + 14,
        y + 43
      );

      ctx.fillStyle = '#1F2937';
      ctx.font = `600 19px ${fontStack}`;
      ctx.textAlign = 'right';
      ctx.fillText(formatMoneyBdt(row.purchasePrice), marginX + col1W + col2W - 14, y + 32);

      ctx.fillStyle = '#0D2B5C';
      ctx.font = `800 20px ${fontStack}`;
      ctx.fillText(formatMoneyBdt(row.linePurchaseTotal), marginX + contentW - 16, y + 32);
      ctx.textAlign = 'left';

      y += rowH;
    });
  }

  // Bottom Grand Total Row
  if (y + 62 > bottomLimitY) {
    finalizePage();
    initPage();
    y = 58;
  }
  ctx.fillStyle = '#FEF3C7';
  ctx.fillRect(marginX, y, contentW, 56);
  ctx.strokeStyle = '#D97706';
  ctx.lineWidth = 2;
  ctx.strokeRect(marginX, y, contentW, 56);

  ctx.fillStyle = '#92400E';
  ctx.font = `800 22px ${fontStack}`;
  ctx.textAlign = 'left';
  ctx.fillText(
    isBn
      ? `সর্বমোট স্টক মূল্য (${report.totalStockUnits} পিস)`
      : `TOTAL STOCK VALUE (${report.totalStockUnits} units)`,
    marginX + 16,
    y + 35
  );
  ctx.textAlign = 'right';
  ctx.fillText(formatMoneyBdt(report.totalStockPurchaseValue), marginX + contentW - 16, y + 35);
  ctx.textAlign = 'left';

  finalizePage();
  return buildPdfFromJpegPages(pages);
}

export function downloadPdfBytes(filename: string, pdfBytes: Uint8Array): void {
  const copy = new Uint8Array(pdfBytes.byteLength);
  copy.set(pdfBytes);
  const blob = new Blob([copy.buffer], { type: 'application/pdf' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}
