import type { Product } from '../types';

export function normalizeBarcodeInput(rawCode: string): string {
  const sanitized = rawCode
    .replace(/[\u0000-\u0009\u000B\u000C\u000E-\u001C\u001E-\u001F\u007F]/g, '')
    .trim();
  const candidates = extractScanCandidates(sanitized);
  return candidates.find((c) => !c.startsWith('{')) ?? sanitized;
}

function cleanMatchKey(value: string | undefined): string {
  return (value ?? '').replace(/[\s-]+/g, '').trim().toLowerCase();
}

export function extractScanCandidates(rawCode: string): string[] {
  const sanitized = rawCode
    .replace(/[\u0000-\u0009\u000B\u000C\u000E-\u001C\u001E-\u001F\u007F]/g, '')
    .replace(/\u001D/g, ';')
    .trim();
  if (!sanitized) return [];

  const set = new Set<string>();
  const addWithVariants = (raw: string) => {
    const clean = raw.replace(/[\u0000-\u001F\u007F]/g, '').trim();
    if (!clean) return;
    set.add(clean);
    const noSpaces = clean.replace(/\s+/g, '');
    if (noSpaces) set.add(noSpaces);
    const noHyphensOrSpaces = clean.replace(/[\s-]+/g, '');
    if (noHyphensOrSpaces) set.add(noHyphensOrSpaces);
    // UPC-A (12 digits) <-> EAN-13 leading-zero equivalence
    if (/^\d{12}$/.test(noHyphensOrSpaces)) {
      set.add(`0${noHyphensOrSpaces}`);
    } else if (/^0\d{12}$/.test(noHyphensOrSpaces)) {
      set.add(noHyphensOrSpaces.slice(1));
    }
    // Extract trailing code from product QR URLs
    if (/^https?:\/\//i.test(clean)) {
      const noQuery = clean.split('?')[0].split('#')[0].replace(/\/+$/, '');
      const tail = noQuery.slice(noQuery.lastIndexOf('/') + 1).trim();
      if (tail.length >= 4 && tail.length <= 48) {
        set.add(tail);
      }
    }
  };

  addWithVariants(sanitized);

  if (sanitized.startsWith('{') && sanitized.endsWith('}')) {
    try {
      const parsed = JSON.parse(sanitized) as Record<string, unknown>;
      for (const key of ['barcode', 'sku', 'code', 'serial', 'serialOrImei', 'imei']) {
        const val = parsed[key];
        if (typeof val === 'string' && val.trim()) addWithVariants(val);
      }
    } catch {
      // ignore invalid JSON
    }
  }

  for (const part of sanitized.split(/[\n;|,]/)) {
    const clean = part.trim();
    const eq = clean.indexOf('=');
    const colon = clean.indexOf(':');
    const idx = Math.min(eq > 0 ? eq : Infinity, colon > 0 ? colon : Infinity);
    if (Number.isFinite(idx) && !/^https?:/i.test(clean)) {
      const value = clean.slice(idx + 1).trim();
      if (value) addWithVariants(value);
    }
  }

  return Array.from(set);
}

export function findProductByScan(
  products: Product[],
  rawCode: string,
  activeOnly = true
): Product | undefined {
  return findProductByScanCandidates(products, [rawCode], activeOnly);
}

export function findProductByScanCandidates(
  products: Product[],
  rawCodes: string[],
  activeOnly = true
): Product | undefined {
  const pool = activeOnly ? products.filter((p) => p.status === 'ACTIVE') : products;
  for (const rawCode of rawCodes) {
    if (!rawCode || !rawCode.trim()) continue;
    const rawCandidates = extractScanCandidates(rawCode);
    const normalizedCandidates = Array.from(
      new Set([
        ...rawCandidates.map((c) => c.trim().toLowerCase()),
        ...rawCandidates.map((c) => cleanMatchKey(c)).filter(Boolean),
      ])
    );
    for (const candidate of normalizedCandidates) {
      const match = pool.find((p) => {
        const b = p.barcode?.trim().toLowerCase() ?? '';
        const s = p.sku?.trim().toLowerCase() ?? '';
        const i = p.serialOrImei?.trim().toLowerCase() ?? '';
        return (
          (b && (b === candidate || cleanMatchKey(p.barcode) === candidate)) ||
          (s && (s === candidate || cleanMatchKey(p.sku) === candidate)) ||
          (i && (i === candidate || cleanMatchKey(p.serialOrImei) === candidate))
        );
      });
      if (match) return match;
    }
  }
  return undefined;
}
