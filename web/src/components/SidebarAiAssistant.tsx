import { memo, useMemo, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import {
  AlertCircle,
  KeyRound,
  Loader2,
  Maximize2,
  RotateCcw,
  Send,
  Sparkles,
  Trash2,
  X,
} from 'lucide-react';
import {
  AiSetupRequiredError,
  askBusinessAiStreaming,
  clearWebAiConfig,
  getActiveWebAiMode,
  getWebAiConfig,
  saveWebAiConfig,
  type AiChatMessage,
} from '../ai/businessAi';
import { formatBdt, type WebStrings } from '../i18n/strings';
import type { ShopAccount, ShopState } from '../types';
import { buildBusinessContext } from '../utils/businessAnalytics';
import { hasPermission } from '../utils/rolePermissions';

interface Props {
  state: ShopState;
  currentAccount: ShopAccount | null;
  t: WebStrings;
  modalOpen: boolean;
  onOpenModal: () => void;
  onCloseModal: () => void;
}

export const SidebarAiAssistant = memo(function SidebarAiAssistant({
  state,
  currentAccount,
  t,
  modalOpen,
  onOpenModal,
  onCloseModal,
}: Props) {
  const canViewProfit = hasPermission(currentAccount, 'VIEW_PROFIT');
  const [question, setQuestion] = useState('');
  const [messages, setMessages] = useState<AiChatMessage[]>([]);
  const [streamingText, setStreamingText] = useState('');
  const [isGenerating, setIsGenerating] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [lastFailedQuestion, setLastFailedQuestion] = useState<string | null>(null);
  const [setupPanelOpen, setSetupPanelOpen] = useState(false);
  const [showAdvancedAppCheck, setShowAdvancedAppCheck] = useState(false);
  const [geminiKeyInput, setGeminiKeyInput] = useState(() => getWebAiConfig().geminiApiKey);
  const [debugTokenInput, setDebugTokenInput] = useState(
    () => getWebAiConfig().appCheckDebugToken
  );
  const [siteKeyInput, setSiteKeyInput] = useState(() => getWebAiConfig().recaptchaSiteKey);
  const [aiMode, setAiMode] = useState<'GEMINI_KEY' | 'FIREBASE_AI'>(() => getActiveWebAiMode());
  const chatScrollRef = useRef<HTMLDivElement | null>(null);

  const todayKpis = useMemo(() => {
    const start = new Date();
    start.setHours(0, 0, 0, 0);
    const todayMs = start.getTime();
    let salesTotal = 0;
    let grossProfit = 0;
    let expenseTotal = 0;
    for (let i = 0; i < state.sales.length; i++) {
      const s = state.sales[i];
      if (s.saleDate >= todayMs) {
        salesTotal += s.grandTotal;
        grossProfit += s.grossProfit;
      }
    }
    for (let i = 0; i < state.expenses.length; i++) {
      const e = state.expenses[i];
      if (e.expenseDate >= todayMs) expenseTotal += e.amount;
    }
    return { todaySalesTotal: salesTotal, todayNetProfit: grossProfit - expenseTotal };
  }, [state.sales, state.expenses]);

  const modalMetrics = useMemo(() => {
    if (!modalOpen) return null;
    let totalCustomerDue = 0;
    for (let i = 0; i < state.customers.length; i++) {
      if (state.customers[i].totalDue > 0) totalCustomerDue += state.customers[i].totalDue;
    }
    let tallyNetReceivable = 0;
    for (let i = 0; i < state.tallyPersons.length; i++) {
      tallyNetReceivable += state.tallyPersons[i].netBalance;
    }
    const useGlobal = Boolean(state.settings.useGlobalMinStockThreshold);
    const globalMin = Math.max(1, state.settings.defaultMinStockThreshold || 5);
    let lowStockCount = 0;
    for (let i = 0; i < state.products.length; i++) {
      const p = state.products[i];
      if (p.status !== 'ACTIVE') continue;
      const threshold = useGlobal ? globalMin : Math.max(1, p.minStockAlert || globalMin);
      if (p.currentStock <= threshold) lowStockCount++;
    }
    return {
      todaySalesTotal: todayKpis.todaySalesTotal,
      todayNetProfit: todayKpis.todayNetProfit,
      totalCustomerDue,
      tallyNetReceivable,
      lowStockCount,
    };
  }, [
    modalOpen,
    todayKpis,
    state.customers,
    state.tallyPersons,
    state.products,
    state.settings.useGlobalMinStockThreshold,
    state.settings.defaultMinStockThreshold,
  ]);

  const latestReply = useMemo(() => {
    if (streamingText) return streamingText;
    for (let i = messages.length - 1; i >= 0; i--) {
      if (!messages[i].isUser) return messages[i].text;
    }
    return '';
  }, [messages, streamingText]);

  const latestQuestion = useMemo(() => {
    for (let i = messages.length - 1; i >= 0; i--) {
      if (messages[i].isUser) return messages[i].text;
    }
    return '';
  }, [messages]);

  function openSetupPanel() {
    const cfg = getWebAiConfig();
    setGeminiKeyInput(cfg.geminiApiKey);
    setDebugTokenInput(cfg.appCheckDebugToken);
    setSiteKeyInput(cfg.recaptchaSiteKey);
    setSetupPanelOpen((prev) => !prev);
  }

  async function saveSetupAndRetry() {
    saveWebAiConfig({
      geminiApiKey: geminiKeyInput,
      appCheckDebugToken: debugTokenInput,
      recaptchaSiteKey: siteKeyInput,
    });
    setAiMode(getActiveWebAiMode());
    setSetupPanelOpen(false);
    setErrorMsg(null);
    if (lastFailedQuestion) {
      await submitQuestion(lastFailedQuestion);
    }
  }

  function resetAiSetup() {
    clearWebAiConfig();
    setGeminiKeyInput('');
    setDebugTokenInput('');
    setSiteKeyInput('');
    setAiMode(getActiveWebAiMode());
  }

  async function submitQuestion(rawQ: string) {
    const clean = rawQ.trim();
    if (!clean || isGenerating) return;

    const historySnapshot = messages;
    const userMsg: AiChatMessage = {
      id: `u_${Date.now()}`,
      isUser: true,
      text: clean,
      timestamp: Date.now(),
    };

    setQuestion('');
    setMessages((prev) => [...prev, userMsg]);
    setStreamingText('');
    setErrorMsg(null);
    setLastFailedQuestion(null);
    setIsGenerating(true);

    try {
      const liveContext = buildBusinessContext(state, Date.now(), { canViewProfit }).promptContext;
      const reply = await askBusinessAiStreaming({
        question: clean,
        liveContext,
        history: historySnapshot,
        language: state.settings.language,
        onPartialText: (acc) => {
          setStreamingText(acc);
          if (chatScrollRef.current) {
            chatScrollRef.current.scrollTop = chatScrollRef.current.scrollHeight;
          }
        },
      });
      setMessages((prev) => [
        ...prev,
        {
          id: `ai_${Date.now()}`,
          isUser: false,
          text: reply,
          timestamp: Date.now(),
        },
      ]);
      setStreamingText('');
      setSetupPanelOpen(false);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : 'AI request failed');
      setLastFailedQuestion(clean);
      setStreamingText('');
      if (err instanceof AiSetupRequiredError) {
        setSetupPanelOpen(true);
      }
    } finally {
      setIsGenerating(false);
    }
  }

  function clearAll() {
    if (isGenerating) return;
    setMessages([]);
    setStreamingText('');
    setErrorMsg(null);
    setLastFailedQuestion(null);
  }

  const quickPrompts = [
    ...(canViewProfit ? [t.aiPromptTodayProfit] : []),
    t.aiPromptWhoOwesMost,
    t.aiPromptLowStock,
    t.aiPromptTallySummary,
  ];

  function renderInlineSetupBox(compact: boolean) {
    return (
      <div className="rounded-xl border border-amber-200 bg-amber-50/90 p-2.5 space-y-2 text-[11px]">
        <div className="flex items-center justify-between gap-2">
          <span className="font-extrabold text-[#0D2B5C]">{t.aiSetupRequiredTitle}</span>
          <button
            type="button"
            onClick={() => setSetupPanelOpen(false)}
            className="rounded p-0.5 text-gray-500 hover:bg-amber-100"
          >
            <X className="h-3.5 w-3.5" />
          </button>
        </div>
        <p className="text-[10px] leading-relaxed text-amber-950">{t.aiSetupRequiredDesc}</p>

        <div>
          <label className="mb-0.5 block text-[10px] font-bold text-[#0D2B5C]">
            {t.aiGeminiKeyLabel}
          </label>
          <input
            type="password"
            value={geminiKeyInput}
            onChange={(e) => setGeminiKeyInput(e.target.value)}
            placeholder={t.aiGeminiKeyPlaceholder}
            className="w-full rounded-lg border border-amber-300 bg-white px-2.5 py-1.5 text-[11px] font-mono-num focus:border-[#1565C0] focus:outline-none"
          />
        </div>

        <button
          type="button"
          onClick={() => setShowAdvancedAppCheck((prev) => !prev)}
          className="text-[10px] font-bold text-[#1565C0] hover:underline"
        >
          {showAdvancedAppCheck ? '▾ ' : '▸ '}
          {t.aiShowAdvancedLabel}
        </button>

        {showAdvancedAppCheck && (
          <div className="space-y-1.5 pt-0.5">
            <input
              type="text"
              value={debugTokenInput}
              onChange={(e) => setDebugTokenInput(e.target.value)}
              placeholder={t.aiAppCheckDebugPlaceholder}
              className="w-full rounded-lg border border-gray-300 bg-white px-2.5 py-1 text-[10px] font-mono-num"
            />
            <input
              type="text"
              value={siteKeyInput}
              onChange={(e) => setSiteKeyInput(e.target.value)}
              placeholder={t.aiRecaptchaSiteKeyLabel}
              className="w-full rounded-lg border border-gray-300 bg-white px-2.5 py-1 text-[10px] font-mono-num"
            />
          </div>
        )}

        <div className={`flex items-center gap-1.5 ${compact ? 'flex-wrap' : ''}`}>
          <button
            type="button"
            onClick={() => void saveSetupAndRetry()}
            className="flex-1 rounded-lg bg-[#1565C0] px-2.5 py-1.5 text-[10px] font-bold text-white hover:bg-[#0D2B5C]"
          >
            {t.aiSaveAndRetry}
          </button>
          {(geminiKeyInput || debugTokenInput || siteKeyInput) && (
            <button
              type="button"
              onClick={resetAiSetup}
              className="rounded-lg border border-gray-300 bg-white px-2 py-1.5 text-[10px] font-bold text-gray-700 hover:bg-gray-50"
            >
              {t.aiClearConfig}
            </button>
          )}
        </div>
      </div>
    );
  }

  return (
    <>
      {/* Sidebar Embedded AI Card (directly below "সেটিংস ও সিঙ্ক") */}
      <div className="rounded-2xl border border-indigo-200/80 bg-white shadow-sm overflow-hidden">
        <div className="bg-gradient-to-r from-[#0D2B5C] to-[#1565C0] px-3 py-2.5 text-white">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-1.5 min-w-0">
              <Sparkles className="h-4 w-4 text-[#FFC400] shrink-0" />
              <div className="min-w-0">
                <p className="truncate text-xs font-extrabold leading-tight">
                  {t.aiAssistantTitle}
                </p>
                <p className="truncate text-[10px] text-blue-100">
                  {aiMode === 'GEMINI_KEY' ? t.aiModeGeminiKey : t.aiAssistantSubtitle}
                </p>
              </div>
            </div>
            <div className="flex items-center gap-0.5 shrink-0">
              <button
                type="button"
                onClick={openSetupPanel}
                title={t.aiConfigureLabel}
                className="rounded-lg p-1 text-blue-100 hover:bg-white/15 hover:text-white"
              >
                <KeyRound className="h-3.5 w-3.5" />
              </button>
              {messages.length > 0 && !isGenerating && (
                <button
                  type="button"
                  onClick={clearAll}
                  title={t.aiClearChat}
                  className="rounded-lg p-1 text-blue-100 hover:bg-white/15 hover:text-white"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              )}
              <button
                type="button"
                onClick={onOpenModal}
                title={t.aiExpandLabel}
                className="rounded-lg p-1 text-blue-100 hover:bg-white/15 hover:text-white"
              >
                <Maximize2 className="h-3.5 w-3.5" />
              </button>
            </div>
          </div>
        </div>

        <div className="p-2.5 space-y-2.5 text-[11px]">
          {setupPanelOpen && renderInlineSetupBox(true)}

          {/* Live KPI Snapshot Strip */}
          <div className={`grid gap-1.5 ${canViewProfit ? 'grid-cols-2' : 'grid-cols-1'}`}>
            <div className="rounded-xl bg-blue-50/80 px-2 py-1.5">
              <p className="text-[9px] font-semibold text-gray-500">{t.aiTodaySalesShort}</p>
              <p className="font-mono-num truncate font-extrabold text-[#1565C0]">
                {formatBdt(todayKpis.todaySalesTotal)}
              </p>
            </div>
            {canViewProfit && (
              <div className="rounded-xl bg-emerald-50/80 px-2 py-1.5">
                <p className="text-[9px] font-semibold text-gray-500">{t.aiTodayProfitShort}</p>
                <p className="font-mono-num truncate font-extrabold text-[#059669]">
                  {formatBdt(todayKpis.todayNetProfit)}
                </p>
              </div>
            )}
          </div>

          {/* Compact Quick Question Chips */}
          <div className="flex flex-wrap gap-1">
            {quickPrompts.slice(0, 3).map((prompt) => (
              <button
                key={prompt}
                type="button"
                disabled={isGenerating}
                onClick={() => void submitQuestion(prompt)}
                className="rounded-lg border border-blue-100 bg-blue-50/60 px-2 py-1 text-left text-[10px] font-semibold text-[#0D2B5C] hover:bg-blue-100 disabled:opacity-50"
              >
                {prompt}
              </button>
            ))}
          </div>

          {/* Latest Response or Empty Hint */}
          <div className="max-h-44 overflow-y-auto rounded-xl border border-gray-100 bg-gray-50/90 p-2.5">
            {isGenerating && !streamingText ? (
              <div className="flex items-center gap-2 text-[#1565C0] font-semibold">
                <Loader2 className="h-3.5 w-3.5 animate-spin shrink-0" />
                <span>{t.aiAnalyzingMsg}</span>
              </div>
            ) : errorMsg ? (
              <div className="space-y-1.5 text-red-700">
                <p className="flex items-start gap-1 text-[10px] font-semibold">
                  <AlertCircle className="h-3.5 w-3.5 shrink-0 mt-0.5" />
                  <span>{errorMsg}</span>
                </p>
                <div className="flex flex-wrap gap-1.5">
                  {lastFailedQuestion && (
                    <button
                      type="button"
                      onClick={() => void submitQuestion(lastFailedQuestion)}
                      className="inline-flex items-center gap-1 rounded-lg bg-red-100 px-2 py-0.5 text-[10px] font-bold text-red-800 hover:bg-red-200"
                    >
                      <RotateCcw className="h-3 w-3" />
                      {t.aiRetryLabel}
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => setSetupPanelOpen(true)}
                    className="inline-flex items-center gap-1 rounded-lg bg-amber-100 px-2 py-0.5 text-[10px] font-bold text-amber-900 hover:bg-amber-200"
                  >
                    <KeyRound className="h-3 w-3" />
                    {t.aiConfigureLabel}
                  </button>
                </div>
              </div>
            ) : latestReply ? (
              <div className="space-y-1">
                {latestQuestion && (
                  <p className="text-[10px] font-bold text-[#1565C0] truncate">
                    Q: {latestQuestion}
                  </p>
                )}
                <p className="whitespace-pre-wrap leading-relaxed text-gray-800">
                  {latestReply}
                </p>
              </div>
            ) : (
              <p className="text-[10px] leading-relaxed text-gray-500">{t.aiWelcomeHint}</p>
            )}
          </div>

          {/* Inline Input Box */}
          <form
            onSubmit={(e) => {
              e.preventDefault();
              void submitQuestion(question);
            }}
            className="flex items-center gap-1.5"
          >
            <input
              value={question}
              onChange={(e) => setQuestion(e.target.value)}
              placeholder={t.aiInputHint}
              className="min-w-0 flex-1 rounded-xl border border-gray-200 bg-white px-2.5 py-1.5 text-[11px] focus:border-[#1565C0] focus:outline-none"
            />
            <button
              type="submit"
              disabled={!question.trim() || isGenerating}
              aria-label={t.aiAskButton}
              className="inline-flex h-8 w-8 shrink-0 items-center justify-center rounded-xl bg-[#1565C0] text-white hover:bg-[#0D2B5C] disabled:opacity-40"
            >
              {isGenerating ? (
                <Loader2 className="h-3.5 w-3.5 animate-spin" />
              ) : (
                <Send className="h-3.5 w-3.5" />
              )}
            </button>
          </form>
        </div>
      </div>

      {/* Expanded Full Chat Modal (portaled so it works on mobile/tablet AND desktop) */}
      {modalOpen &&
        createPortal(
          <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-3 sm:p-5">
            <div className="flex h-[85vh] w-full max-w-2xl flex-col overflow-hidden rounded-2xl bg-white shadow-2xl">
              <div className="flex items-center justify-between bg-gradient-to-r from-[#0D2B5C] to-[#1565C0] px-5 py-3.5 text-white">
                <div className="flex items-center gap-2.5">
                  <Sparkles className="h-5 w-5 text-[#FFC400]" />
                  <div>
                    <h3 className="text-sm font-extrabold">{t.aiAssistantTitle}</h3>
                    <p className="text-[11px] text-blue-100">
                      {aiMode === 'GEMINI_KEY' ? t.aiModeGeminiKey : t.aiAssistantSubtitle}
                    </p>
                  </div>
                </div>
                <div className="flex items-center gap-1.5">
                  <button
                    type="button"
                    onClick={openSetupPanel}
                    className="inline-flex items-center gap-1 rounded-xl bg-white/15 px-2.5 py-1 text-xs font-bold hover:bg-white/25"
                  >
                    <KeyRound className="h-3.5 w-3.5" />
                    {t.aiConfigureLabel}
                  </button>
                  {messages.length > 0 && !isGenerating && (
                    <button
                      type="button"
                      onClick={clearAll}
                      className="inline-flex items-center gap-1 rounded-xl bg-white/15 px-2.5 py-1 text-xs font-bold hover:bg-white/25"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                      {t.aiClearChat}
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={onCloseModal}
                    aria-label={t.close}
                    className="rounded-full p-1.5 hover:bg-white/15"
                  >
                    <X className="h-4 w-4" />
                  </button>
                </div>
              </div>

              {/* Live Metric Pills */}
              {modalMetrics && (
                <div
                  className={`grid grid-cols-2 gap-2 border-b border-gray-100 bg-gray-50/80 px-4 py-3 text-[11px] ${
                    canViewProfit ? 'sm:grid-cols-5' : 'sm:grid-cols-4'
                  }`}
                >
                  <div className="rounded-xl bg-white p-2 border border-gray-200/70">
                    <p className="text-[10px] text-gray-500">{t.aiTodaySalesShort}</p>
                    <p className="font-mono-num font-extrabold text-[#1565C0]">
                      {formatBdt(modalMetrics.todaySalesTotal)}
                    </p>
                  </div>
                  {canViewProfit && (
                    <div className="rounded-xl bg-white p-2 border border-gray-200/70">
                      <p className="text-[10px] text-gray-500">{t.aiTodayProfitShort}</p>
                      <p className="font-mono-num font-extrabold text-[#059669]">
                        {formatBdt(modalMetrics.todayNetProfit)}
                      </p>
                    </div>
                  )}
                  <div className="rounded-xl bg-white p-2 border border-gray-200/70">
                    <p className="text-[10px] text-gray-500">{t.aiDueShort}</p>
                    <p className="font-mono-num font-extrabold text-[#DC2626]">
                      {formatBdt(modalMetrics.totalCustomerDue)}
                    </p>
                  </div>
                  <div className="rounded-xl bg-white p-2 border border-gray-200/70">
                    <p className="text-[10px] text-gray-500">{t.aiTallyShort}</p>
                    <p className="font-mono-num font-extrabold text-[#0D2B5C]">
                      {formatBdt(Math.abs(modalMetrics.tallyNetReceivable))}
                    </p>
                  </div>
                  <div className="rounded-xl bg-white p-2 border border-gray-200/70">
                    <p className="text-[10px] text-gray-500">{t.aiLowStockShort}</p>
                    <p className="font-mono-num font-extrabold text-[#D97706]">
                      {modalMetrics.lowStockCount}
                    </p>
                  </div>
                </div>
              )}

              {/* Conversation History */}
              <div ref={chatScrollRef} className="flex-1 space-y-3 overflow-y-auto p-4 text-xs">
                {setupPanelOpen && renderInlineSetupBox(false)}

                <div className="flex flex-wrap gap-1.5">
                  {quickPrompts.map((prompt) => (
                    <button
                      key={prompt}
                      type="button"
                      disabled={isGenerating}
                      onClick={() => void submitQuestion(prompt)}
                      className="rounded-xl border border-blue-200 bg-blue-50/70 px-3 py-1.5 text-[11px] font-bold text-[#0D2B5C] hover:bg-blue-100 disabled:opacity-50"
                    >
                      {prompt}
                    </button>
                  ))}
                </div>

                {messages.length === 0 && !isGenerating && (
                  <div className="rounded-2xl border border-dashed border-gray-200 bg-gray-50 p-6 text-center text-gray-500">
                    {t.aiWelcomeHint}
                  </div>
                )}

                {messages.map((msg) => (
                  <div
                    key={msg.id}
                    className={`flex ${msg.isUser ? 'justify-end' : 'justify-start'}`}
                  >
                    <div
                      className={`max-w-[85%] rounded-2xl px-4 py-2.5 whitespace-pre-wrap leading-relaxed ${
                        msg.isUser
                          ? 'bg-[#1565C0] text-white'
                          : 'border border-gray-200 bg-gray-50 text-gray-800'
                      }`}
                    >
                      {msg.text}
                    </div>
                  </div>
                ))}

                {isGenerating && (
                  <div className="flex justify-start">
                    <div className="max-w-[85%] rounded-2xl border border-indigo-200 bg-indigo-50/60 px-4 py-2.5 whitespace-pre-wrap leading-relaxed text-gray-800">
                      {streamingText || (
                        <span className="inline-flex items-center gap-2 font-semibold text-[#1565C0]">
                          <Loader2 className="h-4 w-4 animate-spin" />
                          {t.aiAnalyzingMsg}
                        </span>
                      )}
                    </div>
                  </div>
                )}

                {errorMsg && (
                  <div className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-red-200 bg-red-50 px-3 py-2 text-red-700">
                    <span className="flex items-center gap-1.5 font-semibold">
                      <AlertCircle className="h-4 w-4 shrink-0" />
                      {errorMsg}
                    </span>
                    <div className="flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() => setSetupPanelOpen(true)}
                        className="inline-flex items-center gap-1 rounded-lg bg-amber-100 px-2.5 py-1 font-bold text-amber-900 hover:bg-amber-200"
                      >
                        <KeyRound className="h-3.5 w-3.5" />
                        {t.aiConfigureLabel}
                      </button>
                      {lastFailedQuestion && (
                        <button
                          type="button"
                          onClick={() => void submitQuestion(lastFailedQuestion)}
                          className="inline-flex items-center gap-1 rounded-lg bg-red-100 px-2.5 py-1 font-bold text-red-800 hover:bg-red-200"
                        >
                          <RotateCcw className="h-3.5 w-3.5" />
                          {t.aiRetryLabel}
                        </button>
                      )}
                    </div>
                  </div>
                )}
              </div>

              {/* Modal Input */}
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  void submitQuestion(question);
                }}
                className="flex items-center gap-2 border-t border-gray-200 bg-white p-3"
              >
                <input
                  value={question}
                  onChange={(e) => setQuestion(e.target.value)}
                  placeholder={t.aiInputHint}
                  className="flex-1 rounded-xl border border-gray-300 px-3.5 py-2.5 text-xs focus:border-[#1565C0] focus:outline-none"
                />
                <button
                  type="submit"
                  disabled={!question.trim() || isGenerating}
                  className="inline-flex items-center gap-1.5 rounded-xl bg-[#1565C0] px-4 py-2.5 text-xs font-bold text-white hover:bg-[#0D2B5C] disabled:opacity-40"
                >
                  {isGenerating ? (
                    <Loader2 className="h-4 w-4 animate-spin" />
                  ) : (
                    <Send className="h-4 w-4" />
                  )}
                  {t.aiAskButton}
                </button>
              </form>
            </div>
          </div>,
          document.body
        )}
    </>
  );
});
