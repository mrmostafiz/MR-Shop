import { completedMonthsNeedingReport, computeAuditReport } from '../utils/auditCalculations.ts';
import { generateAuditReportPdfBytes } from '../utils/pdfExportWeb.ts';
import type { ShopState } from '../types.ts';

const DRIVE_FILES_API = 'https://www.googleapis.com/drive/v3/files';
const DRIVE_UPLOAD_API = 'https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart';

function escapeQueryString(val: string): string {
  return val.replace(/\\/g, '\\\\').replace(/'/g, "\\'");
}

export async function ensureDriveFolder(
  accessToken: string,
  folderName: string,
  parentFolderId?: string
): Promise<string> {
  const safeName = escapeQueryString(folderName.trim());
  const parentClause = parentFolderId
    ? `'${escapeQueryString(parentFolderId)}' in parents and `
    : "'root' in parents and ";
  const q = `${parentClause}mimeType='application/vnd.google-apps.folder' and name='${safeName}' and trashed=false`;

  const searchRes = await fetch(
    `${DRIVE_FILES_API}?q=${encodeURIComponent(q)}&fields=files(id,name)&pageSize=1`,
    {
      headers: { Authorization: `Bearer ${accessToken}` },
    }
  );
  if (!searchRes.ok) {
    throw new Error(`Google Drive lookup failed (${searchRes.status})`);
  }
  const searchJson = (await searchRes.json()) as { files?: Array<{ id: string; name: string }> };
  const existingId = searchJson.files?.[0]?.id;
  if (existingId) return existingId;

  const createRes = await fetch(DRIVE_FILES_API, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${accessToken}`,
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({
      name: folderName.trim(),
      mimeType: 'application/vnd.google-apps.folder',
      ...(parentFolderId ? { parents: [parentFolderId] } : {}),
    }),
  });
  if (!createRes.ok) {
    throw new Error(`Could not create Google Drive folder ${folderName} (${createRes.status})`);
  }
  const created = (await createRes.json()) as { id: string };
  return created.id;
}

export async function findDriveFileInFolder(
  accessToken: string,
  folderId: string,
  fileName: string
): Promise<string | null> {
  const safeName = escapeQueryString(fileName);
  const safeFolder = escapeQueryString(folderId);
  const q = `'${safeFolder}' in parents and name='${safeName}' and trashed=false`;
  const res = await fetch(
    `${DRIVE_FILES_API}?q=${encodeURIComponent(q)}&fields=files(id,name)&pageSize=1`,
    {
      headers: { Authorization: `Bearer ${accessToken}` },
    }
  );
  if (!res.ok) return null;
  const json = (await res.json()) as { files?: Array<{ id: string }> };
  return json.files?.[0]?.id ?? null;
}

export async function uploadDrivePdfBytes(params: {
  accessToken: string;
  folderId: string;
  fileName: string;
  pdfBytes: Uint8Array;
}): Promise<string> {
  const boundary = `mrshop_pdf_${Date.now()}_${Math.random().toString(36).slice(2)}`;
  const metadataPart = JSON.stringify({
    name: params.fileName,
    parents: [params.folderId],
    mimeType: 'application/pdf',
  });

  const enc = new TextEncoder();
  const head = enc.encode(
    `--${boundary}\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n${metadataPart}\r\n--${boundary}\r\nContent-Type: application/pdf\r\n\r\n`
  );
  const tail = enc.encode(`\r\n--${boundary}--`);

  const body = new Uint8Array(head.length + params.pdfBytes.length + tail.length);
  body.set(head, 0);
  body.set(params.pdfBytes, head.length);
  body.set(tail, head.length + params.pdfBytes.length);

  const res = await fetch(`${DRIVE_UPLOAD_API}&fields=id,name`, {
    method: 'POST',
    headers: {
      Authorization: `Bearer ${params.accessToken}`,
      'Content-Type': `multipart/related; boundary=${boundary}`,
    },
    body,
  });
  if (!res.ok) {
    const errText = await res.text().catch(() => '');
    throw new Error(`Drive PDF upload failed (${res.status}): ${errText.slice(0, 120)}`);
  }
  const uploaded = (await res.json()) as { id: string };
  return uploaded.id;
}

/**
 * Checks completed calendar months and automatically uploads missing Audit PDFs
 * to Google Drive inside `Reports/<MMMM yyyy>/Audit_Report_<Month>_<Year>.pdf`.
 */
export async function syncCompletedMonthlyAuditReportsToDrive(params: {
  state: ShopState;
  accessToken: string;
}): Promise<{ newlyUploadedPeriods: string[] }> {
  const { state, accessToken } = params;
  if (!accessToken) return { newlyUploadedPeriods: [] };

  const allDates: number[] = [
    ...state.sales.map((s) => s.saleDate),
    ...state.expenses.map((e) => e.expenseDate),
    ...state.stockMovements.map((m) => m.createdAt),
    ...state.products.map((p) => p.createdAt),
  ].filter((n) => Number.isFinite(n) && n > 0);

  if (allDates.length === 0) {
    return { newlyUploadedPeriods: [] };
  }

  const earliestMs = Math.min(...allDates);
  const uploadedSet = new Set(state.settings.uploadedAuditMonths ?? []);
  const pendingPeriods = completedMonthsNeedingReport({
    nowMs: Date.now(),
    earliestActivityMs: earliestMs,
    uploadedPeriods: uploadedSet,
  });

  if (pendingPeriods.length === 0) {
    return { newlyUploadedPeriods: [] };
  }

  const reportsRootId = await ensureDriveFolder(accessToken, 'Reports');
  const completedKeys: string[] = [];

  for (const period of pendingPeriods) {
    const monthFolderId = await ensureDriveFolder(accessToken, period.folderName, reportsRootId);
    const existingFileId = await findDriveFileInFolder(
      accessToken,
      monthFolderId,
      period.fileName
    );
    if (existingFileId) {
      completedKeys.push(period.periodKey);
      continue;
    }

    const report = computeAuditReport({
      products: state.products,
      sales: state.sales,
      stockMovements: state.stockMovements,
      expenses: state.expenses,
      startMs: period.startMs,
      endMs: period.endMs,
    });

    const pdfBytes = generateAuditReportPdfBytes({
      report,
      shopName: state.settings.shopName,
      shopPhone: state.settings.shopPhone,
      shopAddress: state.settings.shopAddress,
      language: state.settings.language,
    });

    await uploadDrivePdfBytes({
      accessToken,
      folderId: monthFolderId,
      fileName: period.fileName,
      pdfBytes,
    });

    completedKeys.push(period.periodKey);
  }

  return { newlyUploadedPeriods: completedKeys };
}
