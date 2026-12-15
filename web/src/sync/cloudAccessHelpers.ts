import { sha256HexSafe } from '../utils/passwordHash.ts';

export function isDesktopRuntime(): boolean {
  return (
    typeof window !== 'undefined' &&
    Boolean((window as unknown as { mrShopDesktop?: { isDesktop?: boolean } }).mrShopDesktop?.isDesktop)
  );
}

export function getWebPlatform(): 'DESKTOP' | 'WEB' {
  return isDesktopRuntime() ? 'DESKTOP' : 'WEB';
}

export function getWebAppVersion(): string {
  return isDesktopRuntime() ? '1.9.6-desktop' : '1.9.6-web';
}

export function getDefaultWebDeviceName(): string {
  if (isDesktopRuntime()) {
    return 'Windows PC App';
  }
  if (typeof navigator !== 'undefined') {
    const ua = navigator.userAgent || '';
    if (/Edg\//i.test(ua)) return 'Edge Web Browser';
    if (/Chrome\//i.test(ua)) return 'Chrome Web Browser';
    if (/Firefox\//i.test(ua)) return 'Firefox Web Browser';
    if (/Safari\//i.test(ua)) return 'Safari Web Browser';
  }
  return 'MR Shop Web Browser';
}

export function shopCodeForOwner(ownerUid: string): string {
  const clean = String(ownerUid ?? '')
    .replace(/[^a-zA-Z0-9]/g, '')
    .toUpperCase();
  return clean.slice(0, 8).padEnd(8, 'X');
}

export async function computeAccessDocId(ownerUid: string, staffEmail: string): Promise<string> {
  const normalized = String(staffEmail ?? '').trim().toLowerCase();
  const hash = (await sha256HexSafe(normalized)).slice(0, 24);
  return `${ownerUid}__${hash}`;
}
