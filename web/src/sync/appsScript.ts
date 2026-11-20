import type { SyncQueueEvent } from '../types';

export interface PingResult {
  success: boolean;
  message: string;
  spreadsheetName?: string;
}

export async function pingAppsScript(webAppUrl: string, spreadsheetId: string): Promise<PingResult> {
  if (!webAppUrl || !webAppUrl.startsWith('https://')) {
    return { success: false, message: 'Invalid Apps Script HTTPS URL' };
  }
  try {
    const res = await fetch(webAppUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'text/plain;charset=utf-8' },
      body: JSON.stringify({ action: 'ping', spreadsheetId }),
    });
    const text = await res.text();
    const json = JSON.parse(text) as { ok?: boolean; message?: string; spreadsheetName?: string; error?: string };
    if (json.ok) {
      return {
        success: true,
        message: json.message || 'Connected',
        spreadsheetName: json.spreadsheetName || '',
      };
    }
    return { success: false, message: json.error || 'Apps Script returned an error' };
  } catch (err) {
    return {
      success: false,
      message: err instanceof Error ? err.message : 'Network/CORS error connecting to Apps Script',
    };
  }
}

export async function syncBatchToAppsScript(
  webAppUrl: string,
  spreadsheetId: string,
  events: SyncQueueEvent[]
): Promise<{ success: boolean; acceptedUuids: string[]; error?: string }> {
  if (events.length === 0) return { success: true, acceptedUuids: [] };
  if (!webAppUrl) return { success: false, acceptedUuids: [], error: 'Apps Script URL not configured' };

  try {
    const payload = {
      action: 'syncBatch',
      spreadsheetId,
      events: events.map((ev) => ({
        eventUuid: ev.eventUuid,
        entityType: ev.entityType,
        entityUuid: ev.entityUuid,
        operation: ev.operation,
        payload: safeJsonParse(ev.payloadJson),
        userId: ev.userId,
        createdAt: ev.createdAt,
        updatedAt: ev.updatedAt,
      })),
    };
    const res = await fetch(webAppUrl, {
      method: 'POST',
      headers: { 'Content-Type': 'text/plain;charset=utf-8' },
      body: JSON.stringify(payload),
    });
    const text = await res.text();
    const json = JSON.parse(text) as { ok?: boolean; acceptedUuids?: string[]; error?: string };
    if (!json.ok) {
      return { success: false, acceptedUuids: [], error: json.error || 'Sync rejected by Apps Script' };
    }
    return {
      success: true,
      acceptedUuids: json.acceptedUuids || events.map((e) => e.eventUuid),
    };
  } catch (err) {
    return {
      success: false,
      acceptedUuids: [],
      error: err instanceof Error ? err.message : 'Connection failed',
    };
  }
}

function safeJsonParse(raw: string): unknown {
  try {
    return JSON.parse(raw);
  } catch {
    return raw;
  }
}
