import { useEffect, useState } from 'react';
import type { User } from 'firebase/auth';
import { Cloud, DatabaseBackup, FileSpreadsheet, Lock, ShieldCheck, SlidersHorizontal, Sparkles, Store } from 'lucide-react';
import { signInWithGoogleWeb, signOutFirebaseWeb } from '../sync/firebase';
import { clearWebAiConfig, getWebAiConfig, saveWebAiConfig } from '../ai/businessAi';
import { pingAppsScript } from '../sync/appsScript';
import {
  decryptAndroidBackupEnvelope,
  exportStateAsJson,
  hashPin,
  parsePlainBackupJson,
} from '../utils/backup';
import { formatDateTime, type WebStrings } from '../i18n/strings';
import type { ShopSettings, ShopState } from '../types';

interface Props {
  state: ShopState;
  t: WebStrings;
  firebaseUser: User | null;
  pendingCount: number;
  syncing: boolean;
  syncNotice: string;
  onUpdateSettings: (patch: Partial<ShopSettings>) => void;
  onUpdateThresholdSettings: (params: {
    defaultThreshold: number;
    useGlobalThreshold: boolean;
    notifyLowStock: boolean;
    applyToAllProducts: boolean;
  }) => void;
  onSyncAll: () => void;
  onPullCloud: () => void;
  onRestoreState: (incoming: Partial<ShopState>) => void;
  onLockNow: () => void;
}

export function SettingsPage({
  state,
  t,
  firebaseUser,
  pendingCount,
  syncing,
  syncNotice,
  onUpdateSettings,
  onUpdateThresholdSettings,
  onSyncAll,
  onPullCloud,
  onRestoreState,
  onLockNow,
}: Props) {
  const [shopName, setShopName] = useState(state.settings.shopName);
  const [shopPhone, setShopPhone] = useState(state.settings.shopPhone);
  const [shopAddress, setShopAddress] = useState(state.settings.shopAddress);
  const [appsScriptUrl, setAppsScriptUrl] = useState(state.settings.appsScriptUrl);
  const [spreadsheetId, setSpreadsheetId] = useState(state.settings.spreadsheetId);
  const [pingMessage, setPingMessage] = useState('');
  const [backupMessage, setBackupMessage] = useState('');
  const [recoveryKey, setRecoveryKey] = useState('');
  const [newPin, setNewPin] = useState('');
  const [authError, setAuthError] = useState('');
  const [authLoading, setAuthLoading] = useState(false);
  const [minThreshold, setMinThreshold] = useState(
    String(Math.max(1, state.settings.defaultMinStockThreshold || 5))
  );
  const [useGlobalThreshold, setUseGlobalThreshold] = useState(
    Boolean(state.settings.useGlobalMinStockThreshold)
  );
  const [notifyLowStock, setNotifyLowStock] = useState(state.settings.notifyLowStock !== false);
  const [thresholdSavedMsg, setThresholdSavedMsg] = useState('');
  const [aiGeminiKey, setAiGeminiKey] = useState(() => getWebAiConfig().geminiApiKey);
  const [aiDebugToken, setAiDebugToken] = useState(() => getWebAiConfig().appCheckDebugToken);
  const [aiSiteKey, setAiSiteKey] = useState(() => getWebAiConfig().recaptchaSiteKey);
  const [aiSavedMsg, setAiSavedMsg] = useState('');

  useEffect(() => {
    setShopName(state.settings.shopName);
    setShopPhone(state.settings.shopPhone);
    setShopAddress(state.settings.shopAddress);
    setAppsScriptUrl(state.settings.appsScriptUrl);
    setSpreadsheetId(state.settings.spreadsheetId);
    setMinThreshold(String(Math.max(1, state.settings.defaultMinStockThreshold || 5)));
    setUseGlobalThreshold(Boolean(state.settings.useGlobalMinStockThreshold));
    setNotifyLowStock(state.settings.notifyLowStock !== false);
  }, [
    state.settings.shopName,
    state.settings.shopPhone,
    state.settings.shopAddress,
    state.settings.appsScriptUrl,
    state.settings.spreadsheetId,
    state.settings.defaultMinStockThreshold,
    state.settings.useGlobalMinStockThreshold,
    state.settings.notifyLowStock,
  ]);

  async function handleGoogleLogin() {
    setAuthError('');
    setAuthLoading(true);
    try {
      await signInWithGoogleWeb();
    } catch (err) {
      setAuthError(err instanceof Error ? err.message : 'Google Sign-In failed');
    } finally {
      setAuthLoading(false);
    }
  }

  async function handleTestSheets() {
    onUpdateSettings({ appsScriptUrl: appsScriptUrl.trim(), spreadsheetId: spreadsheetId.trim() });
    setPingMessage('Testing...');
    const res = await pingAppsScript(appsScriptUrl.trim(), spreadsheetId.trim());
    setPingMessage(res.success ? `Connected: ${res.spreadsheetName || res.message}` : `Error: ${res.message}`);
  }

  async function handleRestorePlainFile(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const text = await file.text();
      const restored = parsePlainBackupJson(text);
      onRestoreState(restored);
      setBackupMessage(`Restored backup from ${file.name}`);
    } catch (err) {
      setBackupMessage(err instanceof Error ? err.message : 'Invalid JSON backup');
    }
    e.target.value = '';
  }

  async function handleRestoreEncryptedAndroid(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const text = await file.text();
      if (!recoveryKey.trim()) {
        setBackupMessage('Enter MRSHOP_KEY_V1 recovery key first.');
        return;
      }
      const restored = await decryptAndroidBackupEnvelope(text, recoveryKey);
      onRestoreState(restored);
      setBackupMessage(`Decrypted & restored Android backup (${file.name})`);
    } catch (err) {
      setBackupMessage(err instanceof Error ? err.message : 'Decryption failed');
    }
    e.target.value = '';
  }

  async function handleSetPin(e: React.FormEvent) {
    e.preventDefault();
    const cleaned = newPin.trim();
    if (cleaned.length < 4 || cleaned.length > 8) return;
    const hashed = await hashPin(cleaned);
    onUpdateSettings({ pinEnabled: true, pinHash: hashed });
    setNewPin('');
  }

  return (
    <div className="grid grid-cols-1 gap-5 lg:grid-cols-2">
      {/* Firebase Cloud Sync */}
      <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm space-y-3 text-xs">
        <div className="flex items-center gap-2 border-b border-gray-100 pb-3">
          <Cloud className="h-5 w-5 text-[#1565C0]" />
          <h2 className="text-sm font-extrabold text-[#0D2B5C]">{t.firebaseCloudSync}</h2>
        </div>

        {firebaseUser ? (
          <div className="space-y-3">
            <div className="rounded-xl bg-emerald-50 p-3 text-emerald-900">
              <p className="font-bold">{firebaseUser.displayName || 'Google Account'}</p>
              <p className="text-[11px]">{firebaseUser.email}</p>
              <p className="mt-1 text-[11px] text-emerald-700">
                Pending Queue: <strong>{pendingCount}</strong>
                {state.settings.lastCloudSyncAt > 0 &&
                  ` • Last sync: ${formatDateTime(state.settings.lastCloudSyncAt, state.settings.language)}`}
              </p>
            </div>
            <div className="flex flex-wrap gap-2">
              <button
                disabled={syncing}
                onClick={onSyncAll}
                className="rounded-xl bg-[#1565C0] px-4 py-2 font-bold text-white hover:bg-[#0D2B5C] disabled:opacity-50"
              >
                {t.pushToCloud} & Sync
              </button>
              <button
                disabled={syncing}
                onClick={onPullCloud}
                className="rounded-xl border border-[#1565C0] px-4 py-2 font-bold text-[#1565C0] hover:bg-blue-50 disabled:opacity-50"
              >
                {t.pullFromCloud}
              </button>
              <button
                onClick={() => signOutFirebaseWeb()}
                className="rounded-xl border border-gray-300 px-4 py-2 font-bold text-gray-700"
              >
                {t.signOut}
              </button>
            </div>
          </div>
        ) : (
          <div className="space-y-2.5">
            <p className="text-gray-600">
              Sign in with the same Google account used in the MR Shop Android app to sync Firestore
              records between mobile and desktop.
            </p>
            <button
              disabled={authLoading}
              onClick={handleGoogleLogin}
              className="rounded-xl bg-[#1565C0] px-4 py-2.5 font-bold text-white hover:bg-[#0D2B5C] disabled:opacity-60"
            >
              {authLoading
                ? state.settings.language === 'bn'
                  ? 'ব্রাউজারে সাইন-ইন সম্পন্ন করুন...'
                  : 'Complete sign-in in browser...'
                : t.googleSignIn}
            </button>
            {authError && <p className="text-red-600">{authError}</p>}
          </div>
        )}
        {syncNotice && <p className="rounded-lg bg-gray-100 px-3 py-2 text-gray-700">{syncNotice}</p>}
      </div>

      {/* Google Sheets Apps Script */}
      <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm space-y-3 text-xs">
        <div className="flex items-center gap-2 border-b border-gray-100 pb-3">
          <FileSpreadsheet className="h-5 w-5 text-[#0E9F6E]" />
          <h2 className="text-sm font-extrabold text-[#0D2B5C]">{t.googleSheetsSync}</h2>
        </div>
        <div>
          <label className="mb-1 block font-semibold text-gray-700">{t.appsScriptUrl}</label>
          <input
            value={appsScriptUrl}
            onChange={(e) => setAppsScriptUrl(e.target.value)}
            placeholder="https://script.google.com/macros/s/.../exec"
            className="w-full rounded-xl border border-gray-300 px-3 py-2"
          />
        </div>
        <div>
          <label className="mb-1 block font-semibold text-gray-700">{t.spreadsheetId}</label>
          <input
            value={spreadsheetId}
            onChange={(e) => setSpreadsheetId(e.target.value)}
            className="w-full rounded-xl border border-gray-300 px-3 py-2"
          />
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            onClick={() =>
              onUpdateSettings({
                appsScriptUrl: appsScriptUrl.trim(),
                spreadsheetId: spreadsheetId.trim(),
              })
            }
            className="rounded-xl bg-[#1565C0] px-4 py-2 font-bold text-white"
          >
            {t.save}
          </button>
          <button
            onClick={handleTestSheets}
            className="rounded-xl border border-[#0E9F6E] px-4 py-2 font-bold text-[#0E9F6E]"
          >
            {t.testConnection}
          </button>
        </div>
        {pingMessage && <p className="rounded-lg bg-gray-100 px-3 py-2 text-gray-700">{pingMessage}</p>}
      </div>

      {/* Backup & Restore */}
      <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm space-y-3 text-xs">
        <div className="flex items-center gap-2 border-b border-gray-100 pb-3">
          <DatabaseBackup className="h-5 w-5 text-[#D97706]" />
          <h2 className="text-sm font-extrabold text-[#0D2B5C]">{t.backupAndRestore}</h2>
        </div>

        <div className="flex flex-wrap gap-2">
          <button
            onClick={() => exportStateAsJson(state)}
            className="rounded-xl bg-[#FFC400] px-4 py-2 font-bold text-[#0D2B5C] hover:bg-[#E5AE00]"
          >
            {t.downloadJsonBackup}
          </button>

          <label className="cursor-pointer rounded-xl border border-gray-300 bg-white px-4 py-2 font-bold text-gray-700 hover:bg-gray-50">
            {t.restoreJsonBackup}
            <input type="file" accept=".json,application/json" onChange={handleRestorePlainFile} className="hidden" />
          </label>
        </div>

        <div className="border-t border-gray-100 pt-3 space-y-2">
          <p className="font-semibold text-gray-700">{t.decryptAndroidBackup}</p>
          <input
            type="password"
            placeholder="MRSHOP_KEY_V1:..."
            value={recoveryKey}
            onChange={(e) => setRecoveryKey(e.target.value)}
            className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
          />
          <label className="inline-block cursor-pointer rounded-xl bg-[#0D2B5C] px-4 py-2 font-bold text-white">
            Select Encrypted Android Backup (.json)
            <input type="file" accept=".json,application/json" onChange={handleRestoreEncryptedAndroid} className="hidden" />
          </label>
        </div>
        {backupMessage && <p className="rounded-lg bg-amber-50 px-3 py-2 text-amber-900">{backupMessage}</p>}
      </div>

      {/* Shop Info & PIN Security */}
      <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm space-y-4 text-xs">
        <div className="flex items-center gap-2 border-b border-gray-100 pb-3">
          <Store className="h-5 w-5 text-[#1565C0]" />
          <h2 className="text-sm font-extrabold text-[#0D2B5C]">{t.shopSettings}</h2>
        </div>

        <div className="space-y-2.5">
          <input
            placeholder={t.shopName}
            value={shopName}
            onChange={(e) => setShopName(e.target.value)}
            className="w-full rounded-xl border border-gray-300 px-3 py-2"
          />
          <input
            placeholder={t.shopPhone}
            value={shopPhone}
            onChange={(e) => setShopPhone(e.target.value)}
            className="w-full rounded-xl border border-gray-300 px-3 py-2"
          />
          <input
            placeholder={t.shopAddress}
            value={shopAddress}
            onChange={(e) => setShopAddress(e.target.value)}
            className="w-full rounded-xl border border-gray-300 px-3 py-2"
          />
          <button
            onClick={() =>
              onUpdateSettings({
                shopName: shopName.trim() || 'MR Shop',
                shopPhone: shopPhone.trim(),
                shopAddress: shopAddress.trim(),
              })
            }
            className="rounded-xl bg-[#1565C0] px-4 py-2 font-bold text-white"
          >
            {t.save}
          </button>
        </div>

        <form onSubmit={handleSetPin} className="border-t border-gray-100 pt-3 space-y-2">
          <div className="flex items-center justify-between">
            <span className="flex items-center gap-1.5 font-bold text-[#0D2B5C]">
              <ShieldCheck className="h-4 w-4 text-[#0E9F6E]" />
              {t.pinLock}
            </span>
            {state.settings.pinEnabled && (
              <div className="flex gap-2">
                <button
                  type="button"
                  onClick={onLockNow}
                  className="flex items-center gap-1 rounded-lg bg-amber-100 px-2.5 py-1 font-bold text-amber-800"
                >
                  <Lock className="h-3 w-3" />
                  {t.lockNow}
                </button>
                <button
                  type="button"
                  onClick={() => onUpdateSettings({ pinEnabled: false, pinHash: '' })}
                  className="rounded-lg bg-red-100 px-2.5 py-1 font-bold text-red-700"
                >
                  Disable
                </button>
              </div>
            )}
          </div>
          <div className="flex gap-2">
            <input
              type="password"
              inputMode="numeric"
              minLength={4}
              maxLength={8}
              placeholder={t.enterPin}
              value={newPin}
              onChange={(e) => setNewPin(e.target.value)}
              className="flex-1 rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
            />
            <button type="submit" className="rounded-xl bg-[#0D2B5C] px-4 py-2 font-bold text-white">
              {t.enablePin}
            </button>
          </div>
        </form>

        {/* Minimum Stock Threshold Settings */}
        <div className="border-t border-gray-100 pt-3 space-y-2.5">
          <div className="flex items-center gap-1.5 font-bold text-[#0D2B5C]">
            <SlidersHorizontal className="h-4 w-4 text-[#1565C0]" />
            <span>{t.thresholdSettingsTitle}</span>
          </div>
          <div>
            <label className="mb-1 block font-semibold text-gray-700">{t.defaultMinThresholdLabel}</label>
            <input
              type="number"
              min={1}
              max={9999}
              value={minThreshold}
              onChange={(e) => setMinThreshold(e.target.value)}
              className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
            />
          </div>
          <label className="flex items-center justify-between gap-2 cursor-pointer">
            <span className="text-gray-700">{t.useGlobalThresholdLabel}</span>
            <input
              type="checkbox"
              checked={useGlobalThreshold}
              onChange={(e) => setUseGlobalThreshold(e.target.checked)}
              className="h-4 w-4 accent-[#1565C0]"
            />
          </label>
          <label className="flex items-center justify-between gap-2 cursor-pointer">
            <span className="text-gray-700">{t.enableDashboardStockAlerts}</span>
            <input
              type="checkbox"
              checked={notifyLowStock}
              onChange={(e) => setNotifyLowStock(e.target.checked)}
              className="h-4 w-4 accent-[#1565C0]"
            />
          </label>
          <button
            type="button"
            onClick={() => {
              const parsed = Math.max(1, Math.min(9999, Math.trunc(Number(minThreshold) || 5)));
              onUpdateThresholdSettings({
                defaultThreshold: parsed,
                useGlobalThreshold,
                notifyLowStock,
                applyToAllProducts: false,
              });
              setThresholdSavedMsg(t.thresholdUpdatedMsg);
            }}
            className="rounded-xl bg-[#1565C0] px-4 py-2 font-bold text-white"
          >
            {t.save}
          </button>
          {thresholdSavedMsg && (
            <p className="rounded-lg bg-emerald-50 px-3 py-1.5 text-emerald-800">{thresholdSavedMsg}</p>
          )}
        </div>
      </div>

      {/* MR Shop AI Connection (PC & Web) */}
      <div className="rounded-2xl border border-gray-200 bg-white p-5 shadow-sm space-y-3 text-xs lg:col-span-2">
        <div className="flex items-center justify-between border-b border-gray-100 pb-3">
          <div className="flex items-center gap-2">
            <Sparkles className="h-5 w-5 text-[#1565C0]" />
            <h2 className="text-sm font-extrabold text-[#0D2B5C]">{t.aiSettingsTitle}</h2>
          </div>
          <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-[11px] font-bold text-[#1565C0]">
            {aiGeminiKey.trim() ? t.aiModeGeminiKey : t.aiModeFirebaseAi}
          </span>
        </div>
        <p className="text-gray-600">{t.aiSetupRequiredDesc}</p>
        <div className="grid grid-cols-1 gap-3 md:grid-cols-3">
          <div>
            <label className="mb-1 block font-semibold text-gray-700">{t.aiGeminiKeyLabel}</label>
            <input
              type="password"
              value={aiGeminiKey}
              onChange={(e) => setAiGeminiKey(e.target.value)}
              placeholder={t.aiGeminiKeyPlaceholder}
              className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
            />
          </div>
          <div>
            <label className="mb-1 block font-semibold text-gray-700">{t.aiAppCheckDebugLabel}</label>
            <input
              type="text"
              value={aiDebugToken}
              onChange={(e) => setAiDebugToken(e.target.value)}
              placeholder={t.aiAppCheckDebugPlaceholder}
              className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
            />
          </div>
          <div>
            <label className="mb-1 block font-semibold text-gray-700">{t.aiRecaptchaSiteKeyLabel}</label>
            <input
              type="text"
              value={aiSiteKey}
              onChange={(e) => setAiSiteKey(e.target.value)}
              placeholder="6L..."
              className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
            />
          </div>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            onClick={() => {
              const saved = saveWebAiConfig({
                geminiApiKey: aiGeminiKey,
                appCheckDebugToken: aiDebugToken,
                recaptchaSiteKey: aiSiteKey,
              });
              setAiGeminiKey(saved.geminiApiKey);
              setAiDebugToken(saved.appCheckDebugToken);
              setAiSiteKey(saved.recaptchaSiteKey);
              setAiSavedMsg(
                state.settings.language === 'bn'
                  ? 'AI কনফিগারেশন এই ডিভাইসে সংরক্ষিত হয়েছে।'
                  : 'AI configuration saved locally on this device.'
              );
            }}
            className="rounded-xl bg-[#1565C0] px-4 py-2 font-bold text-white"
          >
            {t.save}
          </button>
          <button
            type="button"
            onClick={() => {
              clearWebAiConfig();
              setAiGeminiKey('');
              setAiDebugToken('');
              setAiSiteKey('');
              setAiSavedMsg(
                state.settings.language === 'bn' ? 'AI সেটিংস রিসেট করা হয়েছে।' : 'AI configuration cleared.'
              );
            }}
            className="rounded-xl border border-gray-300 px-4 py-2 font-bold text-gray-700"
          >
            {t.aiClearConfig}
          </button>
        </div>
        {aiSavedMsg && (
          <p className="rounded-lg bg-emerald-50 px-3 py-1.5 text-emerald-800">{aiSavedMsg}</p>
        )}
      </div>
    </div>
  );
}
