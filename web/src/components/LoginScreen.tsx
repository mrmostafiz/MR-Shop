import { useMemo, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  Eye,
  EyeOff,
  HelpCircle,
  KeyRound,
  Languages,
  Lock,
  ShieldCheck,
  User,
  Wifi,
  WifiOff,
  X,
} from 'lucide-react';
import type { WebStrings } from '../i18n/strings';
import type { LanguageCode, ShopAccount } from '../types';
import { isValidPinFormat } from '../utils/passwordHash';

interface Props {
  shopName: string;
  shopLogoData?: string;
  language: LanguageCode;
  isOnline: boolean;
  accounts: ShopAccount[];
  t: WebStrings;
  onToggleLanguage: () => void;
  onLoginPassword: (
    username: string,
    password: string,
    rememberMe: boolean
  ) => Promise<{ ok: boolean; error?: string }>;
  onLoginPin: (
    username: string,
    pin: string,
    rememberMe: boolean
  ) => Promise<{ ok: boolean; error?: string }>;
  onGoogleLogin: (rememberMe: boolean) => Promise<{ ok: boolean; error?: string }>;
  onVerifyGmailForForgotPin?: (expectedEmail?: string) => Promise<{
    ok: boolean;
    verifiedEmail?: string;
    error?: string;
  }>;
  onResetPinAfterGmailVerify?: (
    newPin: string,
    verifiedEmail?: string
  ) => Promise<{ ok: boolean; error?: string }>;
}

export function LoginScreen({
  shopName,
  shopLogoData,
  language,
  isOnline,
  accounts,
  t,
  onToggleLanguage,
  onLoginPassword,
  onLoginPin,
  onGoogleLogin,
  onVerifyGmailForForgotPin,
  onResetPinAfterGmailVerify,
}: Props) {
  const pinConfiguredAccounts = useMemo(
    () => accounts.filter((a) => a.isActive && a.pinHash.trim().length > 0),
    [accounts]
  );
  const showDefaultHint = useMemo(
    () =>
      accounts.some(
        (a) => a.username.toLowerCase() === 'admin' && a.isActive && a.mustChangePassword
      ),
    [accounts]
  );

  const [mode, setMode] = useState<'pin' | 'password'>(() =>
    pinConfiguredAccounts.length > 0 ? 'pin' : 'password'
  );
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [pin, setPin] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [rememberMe, setRememberMe] = useState(true);
  const [loading, setLoading] = useState(false);
  const [googleLoading, setGoogleLoading] = useState(false);
  const [error, setError] = useState('');

  const [forgotOpen, setForgotOpen] = useState(false);
  const [forgotBusy, setForgotBusy] = useState(false);
  const [forgotVerifiedEmail, setForgotVerifiedEmail] = useState('');
  const [forgotPin, setForgotPin] = useState('');
  const [forgotConfirmPin, setForgotConfirmPin] = useState('');
  const [forgotError, setForgotError] = useState('');
  const [forgotSuccess, setForgotSuccess] = useState('');

  const isDesktopApp =
    typeof window !== 'undefined' && Boolean(window.mrShopDesktop?.isDesktop);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      const res =
        mode === 'pin' && pinConfiguredAccounts.length > 0
          ? await onLoginPin(username.trim(), pin.trim(), rememberMe)
          : await onLoginPassword(username.trim(), password, rememberMe);

      if (!res.ok) {
        if (res.error === 'DISABLED') {
          setError(t.accountDisabledMsg);
        } else {
          setError(res.error || t.invalidCredentialsMsg);
        }
      }
    } finally {
      setLoading(false);
    }
  }

  async function handleGoogleClick() {
    setError('');
    setGoogleLoading(true);
    try {
      const res = await onGoogleLogin(rememberMe);
      if (!res.ok) {
        if (res.error === 'CANCELLED') {
          setError('');
        } else if (res.error === 'OFFLINE') {
          setError(t.googleLoginOfflineMsg);
        } else if (res.error === 'DISABLED') {
          setError(t.accountDisabledMsg);
        } else if (res.error && res.error !== 'GOOGLE_FAILED') {
          setError(`${t.googleLoginFailedMsg} (${res.error})`);
        } else {
          setError(t.googleLoginFailedMsg);
        }
      }
    } finally {
      setGoogleLoading(false);
    }
  }

  async function handleForgotVerifyGmail() {
    if (!onVerifyGmailForForgotPin) return;
    setForgotError('');
    setForgotBusy(true);
    try {
      const candidateEmail = username.includes('@') ? username.trim() : undefined;
      const res = await onVerifyGmailForForgotPin(candidateEmail);
      if (!res.ok || !res.verifiedEmail) {
        setForgotError(res.error || t.googleLoginFailedMsg);
        return;
      }
      setForgotVerifiedEmail(res.verifiedEmail);
    } finally {
      setForgotBusy(false);
    }
  }

  async function handleForgotResetPin(e: React.FormEvent) {
    e.preventDefault();
    if (!onResetPinAfterGmailVerify) return;
    setForgotError('');
    const p1 = forgotPin.trim();
    const p2 = forgotConfirmPin.trim();
    if (!isValidPinFormat(p1)) {
      setForgotError(t.pinFormatError);
      return;
    }
    if (p1 !== p2) {
      setForgotError(t.pinMismatchError);
      return;
    }
    setForgotBusy(true);
    try {
      const res = await onResetPinAfterGmailVerify(p1, forgotVerifiedEmail);
      if (!res.ok) {
        setForgotError(
          res.error === 'NO_MATCHING_GMAIL_ACCOUNT'
            ? t.noMatchingGmailPinResetMsg
            : res.error || t.pinFormatError
        );
        return;
      }
      setForgotSuccess(t.pinUpdatedSuccessMsg);
      setUsername(forgotVerifiedEmail);
      setMode('pin');
      setPin('');
    } finally {
      setForgotBusy(false);
    }
  }

  return (
    <div className="min-h-screen bg-[#F6F7FA] flex flex-col">
      {/* Branded MR Shop Top Header Curve */}
      <div className="bg-[#FFC400] border-b border-[#E5AE00] pb-24 pt-4 px-4 rounded-b-[2rem] shadow-sm">
        <div className="mx-auto max-w-4xl flex items-center justify-between">
          <span
            className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-bold ${
              isOnline ? 'bg-white/90 text-[#0E9F6E]' : 'bg-red-100 text-[#E02424]'
            }`}
          >
            {isOnline ? <Wifi className="h-3.5 w-3.5" /> : <WifiOff className="h-3.5 w-3.5" />}
            {isOnline ? t.online : t.offline}
          </span>

          <button
            type="button"
            onClick={onToggleLanguage}
            className="inline-flex items-center gap-1.5 rounded-xl bg-white/95 px-3 py-1.5 text-xs font-extrabold text-[#0D2B5C] shadow-sm hover:bg-white"
          >
            <Languages className="h-3.5 w-3.5" />
            {language === 'bn' ? 'EN' : 'বাংলা'}
          </button>
        </div>

        <div className="mx-auto max-w-md text-center mt-5">
          <div className="mx-auto mb-3 flex h-16 w-16 items-center justify-center overflow-hidden rounded-2xl bg-white shadow-md border border-[#E5AE00]/40 p-1.5">
            <img
              src={shopLogoData || '/icon.svg'}
              alt={shopName}
              className="h-full w-full object-contain rounded-xl"
            />
          </div>
          <h1 className="text-xl font-extrabold text-[#0D2B5C]">{shopName || t.appName}</h1>
          <p className="mt-1 text-xs font-semibold text-[#0D2B5C]/80">{t.loginSubtitle}</p>
        </div>
      </div>

      {/* Main Login Card */}
      <div className="mx-auto -mt-16 w-full max-w-md px-4 pb-10 flex-1">
        <form
          onSubmit={handleSubmit}
          className="rounded-3xl border border-gray-200 bg-white p-6 shadow-xl space-y-4"
        >
          {/* Gmail-First Sign In */}
          <div className="space-y-2">
            <button
              type="button"
              data-testid="login-google-button"
              onClick={handleGoogleClick}
              disabled={loading || googleLoading}
              className="flex w-full items-center justify-center gap-2.5 rounded-2xl border-2 border-[#1565C0]/25 bg-blue-50/40 py-3 px-4 text-sm font-extrabold text-[#0D2B5C] shadow-xs transition hover:bg-blue-50 hover:border-[#1565C0] disabled:opacity-60"
            >
              {googleLoading ? (
                <span className="h-4 w-4 animate-spin rounded-full border-2 border-[#1565C0] border-t-transparent" />
              ) : (
                <svg className="h-5 w-5 shrink-0" viewBox="0 0 24 24" aria-hidden="true">
                  <path
                    fill="#4285F4"
                    d="M23.49 12.27c0-.79-.07-1.55-.2-2.27H12v4.3h6.46a5.52 5.52 0 0 1-2.39 3.62v3h3.87c2.26-2.08 3.55-5.15 3.55-8.65z"
                  />
                  <path
                    fill="#34A853"
                    d="M12 24c3.24 0 5.95-1.07 7.94-2.91l-3.87-3c-1.07.72-2.45 1.15-4.07 1.15-3.13 0-5.78-2.11-6.73-4.96H1.27v3.1A12 12 0 0 0 12 24z"
                  />
                  <path
                    fill="#FBBC05"
                    d="M5.27 14.28A7.2 7.2 0 0 1 4.9 12c0-.79.14-1.56.37-2.28V6.62H1.27A12 12 0 0 0 0 12c0 1.94.46 3.77 1.27 5.38l4-3.1z"
                  />
                  <path
                    fill="#EA4335"
                    d="M12 4.76c1.76 0 3.34.61 4.58 1.8l3.44-3.44C17.95 1.19 15.24 0 12 0A12 12 0 0 0 1.27 6.62l4 3.1C6.22 6.87 8.87 4.76 12 4.76z"
                  />
                </svg>
              )}
              <span>{googleLoading ? '...' : t.continueWithGoogle}</span>
            </button>
            <p className="text-center text-[11px] leading-relaxed text-gray-500">
              {isDesktopApp ? t.googleLoginDesktopHint : t.googlePersonalGmailHint}
            </p>
          </div>

          <div className="relative flex items-center py-0.5">
            <div className="flex-grow border-t border-gray-200" />
            <span className="mx-3 shrink-0 text-[11px] font-bold uppercase tracking-wider text-gray-400">
              {t.orContinueWith}
            </span>
            <div className="flex-grow border-t border-gray-200" />
          </div>

          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <div className="flex h-8 w-8 items-center justify-center rounded-xl bg-[#DCE8FF] text-[#1565C0]">
                <Lock className="h-4 w-4" />
              </div>
              <h2 className="text-base font-extrabold text-[#0D2B5C]">{t.loginTitle}</h2>
            </div>

            {pinConfiguredAccounts.length > 0 && (
              <div className="inline-flex rounded-xl bg-gray-100 p-1 text-[11px] font-bold">
                <button
                  type="button"
                  onClick={() => {
                    setMode('pin');
                    setError('');
                  }}
                  className={`rounded-lg px-2.5 py-1 transition ${
                    mode === 'pin'
                      ? 'bg-[#1565C0] text-white shadow-sm'
                      : 'text-gray-600 hover:text-[#0D2B5C]'
                  }`}
                >
                  {t.pinModeLabel}
                </button>
                <button
                  type="button"
                  onClick={() => {
                    setMode('password');
                    setError('');
                  }}
                  className={`rounded-lg px-2.5 py-1 transition ${
                    mode === 'password'
                      ? 'bg-[#1565C0] text-white shadow-sm'
                      : 'text-gray-600 hover:text-[#0D2B5C]'
                  }`}
                >
                  {t.passwordModeLabel}
                </button>
              </div>
            )}
          </div>

          {showDefaultHint && mode === 'password' && (
            <div className="flex items-center justify-between gap-2 rounded-2xl border border-amber-200 bg-amber-50/90 px-3.5 py-2.5 text-xs">
              <div className="min-w-0">
                <p className="font-bold text-amber-900">{t.defaultAdminHintTitle}</p>
                <p className="text-[11px] text-amber-800 font-mono-num">{t.defaultAdminHintCreds}</p>
              </div>
              <button
                type="button"
                onClick={() => {
                  setMode('password');
                  setUsername('admin');
                  setPassword('ChangeMe123!');
                  setError('');
                }}
                className="shrink-0 rounded-lg bg-[#FFC400] px-2.5 py-1 text-[11px] font-extrabold text-[#0D2B5C] hover:bg-[#E5AE00]"
              >
                {t.fillDefaultAdminLabel}
              </button>
            </div>
          )}

          <div>
            <label className="mb-1.5 block text-xs font-bold text-gray-700">
              {t.usernameLabel}
            </label>
            <div className="relative">
              <User className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-400" />
              <input
                type="text"
                autoComplete="username"
                required={mode !== 'pin' || pinConfiguredAccounts.length === 0}
                value={username}
                onChange={(e) => {
                  setUsername(e.target.value);
                  if (error) setError('');
                }}
                placeholder={mode === 'pin' ? 'Gmail / admin (optional)' : 'Gmail / admin'}
                className="w-full rounded-xl border border-gray-300 py-2.5 pl-9 pr-3 text-sm font-medium text-[#0D2B5C] focus:border-[#1565C0] focus:outline-none"
              />
            </div>
          </div>

          {mode === 'password' || pinConfiguredAccounts.length === 0 ? (
            <div>
              <label className="mb-1.5 block text-xs font-bold text-gray-700">
                {t.passwordLabel}
              </label>
              <div className="relative">
                <KeyRound className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-400" />
                <input
                  type={showPassword ? 'text' : 'password'}
                  autoComplete="current-password"
                  required
                  value={password}
                  onChange={(e) => {
                    setPassword(e.target.value);
                    if (error) setError('');
                  }}
                  placeholder="••••••••"
                  className="w-full rounded-xl border border-gray-300 py-2.5 pl-9 pr-10 text-sm font-medium text-[#0D2B5C] focus:border-[#1565C0] focus:outline-none"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((s) => !s)}
                  aria-label="Toggle password visibility"
                  className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded-lg p-1 text-gray-400 hover:text-gray-700"
                >
                  {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
                </button>
              </div>
            </div>
          ) : (
            <div>
              <label className="mb-1.5 block text-xs font-bold text-gray-700">
                {t.pinSixToEightHint}
              </label>
              <div className="relative">
                <ShieldCheck className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-400" />
                <input
                  type="password"
                  inputMode="numeric"
                  maxLength={8}
                  required
                  value={pin}
                  onChange={(e) => {
                    setPin(e.target.value.replace(/\D/g, '').slice(0, 8));
                    if (error) setError('');
                  }}
                  placeholder="••••••"
                  className="w-full rounded-xl border border-gray-300 py-2.5 pl-9 pr-3 font-mono-num text-base tracking-[0.35em] text-[#0D2B5C] focus:border-[#1565C0] focus:outline-none"
                />
              </div>
            </div>
          )}

          <div className="flex items-center justify-between text-xs">
            <label className="inline-flex cursor-pointer items-center gap-2 font-medium text-gray-700">
              <input
                type="checkbox"
                checked={rememberMe}
                onChange={(e) => setRememberMe(e.target.checked)}
                className="h-4 w-4 rounded accent-[#1565C0]"
              />
              <span>{t.keepSignedInLabel}</span>
            </label>

            <button
              type="button"
              onClick={() => {
                setForgotVerifiedEmail('');
                setForgotPin('');
                setForgotConfirmPin('');
                setForgotError('');
                setForgotSuccess('');
                setForgotOpen(true);
              }}
              className="inline-flex items-center gap-1 font-bold text-[#1565C0] hover:underline"
            >
              <HelpCircle className="h-3.5 w-3.5" />
              <span>{t.forgotPinBtn}</span>
            </button>
          </div>

          {error && (
            <div className="flex items-center gap-2 rounded-xl border border-red-200 bg-red-50 px-3 py-2.5 text-xs font-semibold text-[#E02424]">
              <AlertCircle className="h-4 w-4 shrink-0" />
              <span>{error}</span>
            </div>
          )}

          <button
            type="submit"
            disabled={loading || googleLoading}
            className="w-full rounded-xl bg-[#1565C0] py-3 text-sm font-extrabold text-white shadow-sm transition hover:bg-[#0D2B5C] disabled:opacity-60"
          >
            {loading ? '...' : t.signInButton}
          </button>
        </form>
      </div>

      {forgotOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <div className="w-full max-w-sm rounded-2xl bg-white p-5 shadow-2xl space-y-3 text-xs">
            <div className="flex items-center justify-between border-b border-gray-100 pb-2.5">
              <h3 className="text-sm font-extrabold text-[#0D2B5C]">{t.forgotPinVerifyTitle}</h3>
              <button
                type="button"
                onClick={() => setForgotOpen(false)}
                className="rounded-full p-1 text-gray-500 hover:bg-gray-100"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            {forgotSuccess ? (
              <div className="space-y-3">
                <div className="flex items-center gap-2 rounded-xl bg-emerald-50 p-3 font-bold text-emerald-800">
                  <CheckCircle2 className="h-4 w-4 shrink-0" />
                  <span>{forgotSuccess}</span>
                </div>
                <button
                  type="button"
                  onClick={() => setForgotOpen(false)}
                  className="w-full rounded-xl bg-[#1565C0] py-2 font-bold text-white"
                >
                  {t.close}
                </button>
              </div>
            ) : !forgotVerifiedEmail ? (
              <div className="space-y-3">
                <p className="leading-relaxed text-gray-600">{t.forgotPinVerifyDesc}</p>
                {onVerifyGmailForForgotPin && onResetPinAfterGmailVerify ? (
                  <button
                    type="button"
                    disabled={forgotBusy || !isOnline}
                    onClick={() => void handleForgotVerifyGmail()}
                    className="w-full rounded-xl bg-[#1565C0] py-2.5 font-extrabold text-white hover:bg-[#0D2B5C] disabled:opacity-50"
                  >
                    {forgotBusy ? '...' : t.verifyWithGmailBtn}
                  </button>
                ) : (
                  <p className="leading-relaxed text-gray-600">{t.forgotPasswordHelpMsg}</p>
                )}
                {forgotError && <p className="font-semibold text-[#E02424]">{forgotError}</p>}
              </div>
            ) : (
              <form onSubmit={(e) => void handleForgotResetPin(e)} className="space-y-2.5">
                <p className="rounded-xl bg-emerald-50 px-3 py-1.5 font-bold text-emerald-800">
                  {forgotVerifiedEmail}
                </p>
                <input
                  type="password"
                  inputMode="numeric"
                  required
                  minLength={6}
                  maxLength={8}
                  value={forgotPin}
                  onChange={(e) => setForgotPin(e.target.value.replace(/\D/g, '').slice(0, 8))}
                  placeholder={t.newPinLabel}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
                />
                <input
                  type="password"
                  inputMode="numeric"
                  required
                  minLength={6}
                  maxLength={8}
                  value={forgotConfirmPin}
                  onChange={(e) => setForgotConfirmPin(e.target.value.replace(/\D/g, '').slice(0, 8))}
                  placeholder={t.confirmPinLabel}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
                />
                {forgotError && <p className="font-semibold text-[#E02424]">{forgotError}</p>}
                <button
                  type="submit"
                  disabled={forgotBusy}
                  className="w-full rounded-xl bg-[#0E9F6E] py-2.5 font-extrabold text-white disabled:opacity-50"
                >
                  {forgotBusy ? '...' : t.updatePinBtn}
                </button>
              </form>
            )}

            <p className="border-t border-gray-100 pt-2 text-[11px] leading-relaxed text-gray-500">
              {t.forgotPasswordHelpMsg}
            </p>
          </div>
        </div>
      )}
    </div>
  );
}
