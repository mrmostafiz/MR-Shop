import {
  getAI,
  getGenerativeModel,
  GoogleAIBackend,
  type Content,
  type GenerativeModel,
} from 'firebase/ai';
import {
  initializeAppCheck,
  ReCaptchaEnterpriseProvider,
  ReCaptchaV3Provider,
} from 'firebase/app-check';
import { firebaseApp } from '../sync/firebase';
import type { LanguageCode } from '../types';
import {
  AiSetupRequiredError,
  extractGeminiTextFromPayload,
  isAppCheckOrAuthError,
  parseGeminiSseLine,
} from './aiHelpers';

export { AiSetupRequiredError, extractGeminiTextFromPayload, isAppCheckOrAuthError, parseGeminiSseLine };

export interface AiChatMessage {
  id: string;
  isUser: boolean;
  text: string;
  timestamp: number;
}

export interface WebAiConfig {
  geminiApiKey: string;
  appCheckDebugToken: string;
  recaptchaSiteKey: string;
}

const AI_CONFIG_STORAGE_KEY = 'mr_shop_web_ai_config_v1';

// Firebase AI Logic models (used with Firebase App Check)
const FIREBASE_PRIMARY_MODEL = 'gemini-4-hydrogen';
const FIREBASE_FALLBACK_MODEL = 'gemini-3.5-flash-lite';

// Direct Gemini Developer API models (used when user supplies their own local Gemini API key)
const GEMINI_API_PRIMARY_MODEL = 'gemini-2.5-flash';
const GEMINI_API_FALLBACK_MODEL = 'gemini-2.5-flash-lite';

const PRIMARY_TIMEOUT_MS = 25_000;
const FALLBACK_TIMEOUT_MS = 35_000;

const SYSTEM_INSTRUCTION =
  'You are the dedicated Business Analyst AI embedded inside the MR Shop Electronics management app. ' +
  'Every prompt includes the latest live shop database snapshot (sales, net profit, expenses, cash book, ' +
  'inventory stock, low-stock alerts, customer/supplier dues, and Tally Khata personal credit ledger with purpose, date & time). ' +
  'Answer ONLY using exact numbers and facts from the provided live snapshot — never invent figures. ' +
  'If a requested record or person does not exist in the snapshot, state that clearly. ' +
  "Match the user's question language cleanly (clear natural Bengali/Bangla by default if asked in Bangla or when shop language is Bangla; clear English when asked in English). " +
  'Format answers concisely with short bullet points and BDT (৳) figures so a shop owner can read them fast.';

let primaryModelCache: GenerativeModel | null = null;
let fallbackModelCache: GenerativeModel | null = null;
let appCheckInitSignature: string | null = null;

export function getWebAiConfig(): WebAiConfig {
  try {
    if (typeof localStorage === 'undefined') {
      return { geminiApiKey: '', appCheckDebugToken: '', recaptchaSiteKey: '' };
    }
    const raw = localStorage.getItem(AI_CONFIG_STORAGE_KEY);
    if (!raw) {
      return { geminiApiKey: '', appCheckDebugToken: '', recaptchaSiteKey: '' };
    }
    const parsed = JSON.parse(raw) as Partial<WebAiConfig>;
    return {
      geminiApiKey: String(parsed.geminiApiKey ?? '').trim(),
      appCheckDebugToken: String(parsed.appCheckDebugToken ?? '').trim(),
      recaptchaSiteKey: String(parsed.recaptchaSiteKey ?? '').trim(),
    };
  } catch {
    return { geminiApiKey: '', appCheckDebugToken: '', recaptchaSiteKey: '' };
  }
}

export function saveWebAiConfig(next: Partial<WebAiConfig>): WebAiConfig {
  const cur = getWebAiConfig();
  const merged: WebAiConfig = {
    geminiApiKey: (next.geminiApiKey !== undefined ? next.geminiApiKey : cur.geminiApiKey).trim(),
    appCheckDebugToken: (
      next.appCheckDebugToken !== undefined ? next.appCheckDebugToken : cur.appCheckDebugToken
    ).trim(),
    recaptchaSiteKey: (
      next.recaptchaSiteKey !== undefined ? next.recaptchaSiteKey : cur.recaptchaSiteKey
    ).trim(),
  };
  try {
    if (typeof localStorage !== 'undefined') {
      localStorage.setItem(AI_CONFIG_STORAGE_KEY, JSON.stringify(merged));
    }
  } catch {
    // Ignore storage quota errors
  }
  primaryModelCache = null;
  fallbackModelCache = null;
  return merged;
}

export function clearWebAiConfig(): void {
  try {
    if (typeof localStorage !== 'undefined') {
      localStorage.removeItem(AI_CONFIG_STORAGE_KEY);
    }
  } catch {
    // Ignore
  }
  primaryModelCache = null;
  fallbackModelCache = null;
}

export function getActiveWebAiMode(): 'GEMINI_KEY' | 'FIREBASE_AI' {
  return getWebAiConfig().geminiApiKey ? 'GEMINI_KEY' : 'FIREBASE_AI';
}

function ensureWebAppCheckInitialized(cfg: WebAiConfig): void {
  const debugToken = cfg.appCheckDebugToken;
  const siteKey = cfg.recaptchaSiteKey;
  if (!debugToken && !siteKey) return;

  const sig = `${debugToken}::${siteKey}`;
  if (appCheckInitSignature === sig) return;

  if (debugToken) {
    (globalThis as Record<string, unknown>).FIREBASE_APPCHECK_DEBUG_TOKEN = debugToken;
  }

  try {
    if (siteKey && !debugToken) {
      initializeAppCheck(firebaseApp, {
        provider: new ReCaptchaEnterpriseProvider(siteKey),
        isTokenAutoRefreshEnabled: true,
      });
    } else {
      initializeAppCheck(firebaseApp, {
        provider: new ReCaptchaV3Provider(
          siteKey || '6LeIxAcTAAAAAJcZVRqyHh71UMIEGNQ_MXjiZKhI'
        ),
        isTokenAutoRefreshEnabled: true,
      });
    }
    appCheckInitSignature = sig;
  } catch {
    // App Check can only be initialized once per FirebaseApp instance in a browser session
    appCheckInitSignature = sig;
  }
}

function getFirebaseModel(isFallback: boolean, cfg: WebAiConfig): GenerativeModel {
  ensureWebAppCheckInitialized(cfg);
  if (isFallback && fallbackModelCache) return fallbackModelCache;
  if (!isFallback && primaryModelCache) return primaryModelCache;

  const ai = getAI(firebaseApp, { backend: new GoogleAIBackend() });
  const model = getGenerativeModel(ai, {
    model: isFallback ? FIREBASE_FALLBACK_MODEL : FIREBASE_PRIMARY_MODEL,
    systemInstruction: SYSTEM_INSTRUCTION,
    generationConfig: {
      maxOutputTokens: 2048,
    },
  });
  if (isFallback) {
    fallbackModelCache = model;
  } else {
    primaryModelCache = model;
  }
  return model;
}

function isTransientAiError(err: unknown): boolean {
  const msg = (err instanceof Error ? err.message : String(err ?? '')).toLowerCase();
  if (!msg) return false;
  if (msg.includes('app check') || /\b(400|401|403)\b/.test(msg)) {
    return false;
  }
  return (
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

async function streamFromFirebaseModel(
  model: GenerativeModel,
  chatHistory: Content[],
  prompt: string,
  timeoutMs: number,
  onPartialText: (accumulated: string) => void
): Promise<string> {
  let timerId: ReturnType<typeof setTimeout> | undefined;
  const timeoutPromise = new Promise<never>((_, reject) => {
    timerId = setTimeout(() => {
      reject(new Error(`AI request timed out after ${timeoutMs}ms`));
    }, timeoutMs);
  });

  try {
    const runPromise = (async () => {
      const chat = model.startChat({ history: chatHistory });
      const result = await chat.sendMessageStream(prompt);
      let accumulated = '';
      for await (const chunk of result.stream) {
        const delta = chunk.text();
        if (delta) {
          accumulated += delta;
          onPartialText(accumulated);
        }
      }
      const trimmed = accumulated.trim();
      if (!trimmed) {
        throw new Error('AI returned an empty response. Please try again.');
      }
      return trimmed;
    })();

    return await Promise.race([runPromise, timeoutPromise]);
  } finally {
    if (timerId !== undefined) clearTimeout(timerId);
  }
}

async function streamFromDirectGeminiKey(params: {
  apiKey: string;
  modelName: string;
  chatHistory: Content[];
  userTurnPrompt: string;
  timeoutMs: number;
  onPartialText: (accumulated: string) => void;
}): Promise<string> {
  const controller = new AbortController();
  const timerId = setTimeout(() => controller.abort(), params.timeoutMs);

  try {
    const url =
      `https://generativelanguage.googleapis.com/v1beta/models/` +
      `${encodeURIComponent(params.modelName)}:streamGenerateContent?alt=sse&key=${encodeURIComponent(params.apiKey)}`;

    const contents = [
      ...params.chatHistory.map((item) => ({
        role: item.role,
        parts: item.parts.map((p) => ({ text: 'text' in p ? String(p.text ?? '') : '' })),
      })),
      { role: 'user', parts: [{ text: params.userTurnPrompt }] },
    ];

    const res = await fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      signal: controller.signal,
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: SYSTEM_INSTRUCTION }] },
        contents,
        generationConfig: {
          maxOutputTokens: 2048,
        },
      }),
    });

    if (!res.ok) {
      let detail = `HTTP ${res.status}`;
      try {
        const errJson = (await res.json()) as { error?: { message?: string } };
        if (errJson?.error?.message) {
          detail = `[${res.status}] ${errJson.error.message}`;
        }
      } catch {
        // Ignore body parse failure
      }
      throw new Error(detail);
    }

    if (!res.body) {
      const json = (await res.json()) as unknown;
      const text = extractGeminiTextFromPayload(json).trim();
      if (!text) throw new Error('AI returned an empty response.');
      params.onPartialText(text);
      return text;
    }

    const reader = res.body.getReader();
    const decoder = new TextDecoder();
    let buffer = '';
    let accumulated = '';

    while (true) {
      const { value, done } = await reader.read();
      if (done) break;
      buffer += decoder.decode(value, { stream: true });
      const lines = buffer.split('\n');
      buffer = lines.pop() ?? '';
      for (const line of lines) {
        const delta = parseGeminiSseLine(line);
        if (delta) {
          accumulated += delta;
          params.onPartialText(accumulated);
        }
      }
    }

    if (buffer.trim()) {
      const delta = parseGeminiSseLine(buffer);
      if (delta) {
        accumulated += delta;
        params.onPartialText(accumulated);
      }
    }

    const finalTrimmed = accumulated.trim();
    if (!finalTrimmed) {
      throw new Error('AI returned an empty response. Please try again.');
    }
    return finalTrimmed;
  } finally {
    clearTimeout(timerId);
  }
}

export async function askBusinessAiStreaming(params: {
  question: string;
  liveContext: string;
  history: AiChatMessage[];
  language: LanguageCode;
  onPartialText: (accumulated: string) => void;
}): Promise<string> {
  const trimmed = params.question.trim();
  if (!trimmed) throw new Error('Question cannot be blank');

  const chatHistory: Content[] = params.history
    .slice(-8)
    .filter((m) => m.text.trim().length > 0)
    .map((m) => ({
      role: m.isUser ? 'user' : 'model',
      parts: [{ text: m.text }],
    }));

  const langHint = params.language === 'bn' ? 'বাংলায় (Bangla)' : 'English';
  const userTurnPrompt =
    `[LIVE SHOP DATA]\n${params.liveContext}\n[END LIVE SHOP DATA]\n\n` +
    `Preferred response language if question is ambiguous: ${langHint}\n` +
    `Shop owner's question: ${trimmed}`;

  const cfg = getWebAiConfig();

  if (cfg.geminiApiKey) {
    try {
      return await streamFromDirectGeminiKey({
        apiKey: cfg.geminiApiKey,
        modelName: GEMINI_API_PRIMARY_MODEL,
        chatHistory,
        userTurnPrompt,
        timeoutMs: PRIMARY_TIMEOUT_MS,
        onPartialText: params.onPartialText,
      });
    } catch (err) {
      if (!isTransientAiError(err)) {
        throw err;
      }
      return await streamFromDirectGeminiKey({
        apiKey: cfg.geminiApiKey,
        modelName: GEMINI_API_FALLBACK_MODEL,
        chatHistory,
        userTurnPrompt,
        timeoutMs: FALLBACK_TIMEOUT_MS,
        onPartialText: params.onPartialText,
      });
    }
  }

  try {
    return await streamFromFirebaseModel(
      getFirebaseModel(false, cfg),
      chatHistory,
      userTurnPrompt,
      PRIMARY_TIMEOUT_MS,
      params.onPartialText
    );
  } catch (err) {
    if (isAppCheckOrAuthError(err)) {
      const msg =
        params.language === 'bn'
          ? 'পিসি/ওয়েব অ্যাপে Firebase App Check টোকেন চালু নেই। AI ব্যবহার করতে আপনার Gemini API Key অথবা Web App Check Token যোগ করুন।'
          : 'Firebase Web App Check is not configured yet. Add your Gemini API Key or Web App Check Debug Token to activate AI.';
      throw new AiSetupRequiredError(msg);
    }
    if (!isTransientAiError(err)) {
      throw err;
    }
    try {
      return await streamFromFirebaseModel(
        getFirebaseModel(true, cfg),
        chatHistory,
        userTurnPrompt,
        FALLBACK_TIMEOUT_MS,
        params.onPartialText
      );
    } catch (fallbackErr) {
      if (isAppCheckOrAuthError(fallbackErr)) {
        const msg =
          params.language === 'bn'
            ? 'পিসি/ওয়েব অ্যাপে Firebase App Check টোকেন চালু নেই। AI ব্যবহার করতে আপনার Gemini API Key অথবা Web App Check Token যোগ করুন।'
            : 'Firebase Web App Check is not configured yet. Add your Gemini API Key or Web App Check Debug Token to activate AI.';
        throw new AiSetupRequiredError(msg);
      }
      throw fallbackErr;
    }
  }
}
