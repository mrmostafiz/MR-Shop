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
    msg.includes('api key not valid') ||
    /\b401\b/.test(msg)
  );
}

export function isModelFallbackEligibleError(err: unknown): boolean {
  const msg = (err instanceof Error ? err.message : String(err ?? '')).toLowerCase();
  if (!msg) return false;
  if (
    msg.includes('app check') ||
    msg.includes('api key not valid') ||
    /\b(400|401|403)\b/.test(msg)
  ) {
    return false;
  }
  return (
    /\b404\b/.test(msg) ||
    msg.includes('no longer available') ||
    msg.includes('not found') ||
    msg.includes('timeout') ||
    msg.includes('deadline') ||
    msg.includes('abort') ||
    msg.includes('unavailable') ||
    msg.includes('overloaded') ||
    msg.includes('high demand') ||
    msg.includes('resource_exhausted') ||
    msg.includes('resource exhausted') ||
    msg.includes('quota') ||
    msg.includes('rate limit') ||
    /\b(429|503|504)\b/.test(msg)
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
