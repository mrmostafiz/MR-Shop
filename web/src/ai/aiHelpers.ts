export class AiSetupRequiredError extends Error {
  constructor(message: string) {
    super(message);
    this.name = 'AiSetupRequiredError';
  }
}

export function isAppCheckOrAuthError(err: unknown): boolean {
  if (err instanceof AiSetupRequiredError) return true;
  const msg = (err instanceof Error ? err.message : String(err ?? '')).toLowerCase();
  return (
    msg.includes('app check') ||
    msg.includes('appcheck') ||
    msg.includes('unauthenticated') ||
    /\b401\b/.test(msg)
  );
}

export function extractGeminiTextFromPayload(payload: unknown): string {
  if (!payload || typeof payload !== 'object') return '';
  const candidates = (payload as { candidates?: unknown[] }).candidates;
  if (!Array.isArray(candidates) || candidates.length === 0) return '';
  const parts = (candidates[0] as { content?: { parts?: Array<{ text?: unknown }> } })?.content
    ?.parts;
  if (!Array.isArray(parts)) return '';
  return parts.map((p) => (typeof p?.text === 'string' ? p.text : '')).join('');
}

export function parseGeminiSseLine(line: string): string {
  const trimmed = line.trim();
  if (!trimmed.startsWith('data:')) return '';
  const jsonPart = trimmed.slice(5).trim();
  if (!jsonPart || jsonPart === '[DONE]') return '';
  try {
    const parsed = JSON.parse(jsonPart) as unknown;
    return extractGeminiTextFromPayload(parsed);
  } catch {
    return '';
  }
}
