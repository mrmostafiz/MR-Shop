import { useEffect, useState } from 'react';
import { Fingerprint, HelpCircle, Lock, X } from 'lucide-react';
import type { WebStrings } from '../i18n/strings';
import { isPlatformBiometricSupported, verifyPlatformBiometric } from '../utils/biometricWeb';
import { isValidPinFormat, verifyPinFlexible } from '../utils/passwordHash';

interface Props {
  pinHash: string;
  shopName: string;
  accountEmail?: string;
  accountBiometricCredentialId?: string;
  biometricEnabled?: boolean;
  t: WebStrings;
  onUnlock: () => void;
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

export function LockOverlay({
  pinHash,
  shopName,
  accountEmail,
  accountBiometricCredentialId,
  biometricEnabled,
  t,
  onUnlock,
  onVerifyGmailForForgotPin,
  onResetPinAfterGmailVerify,
}: Props) {
  const [pin, setPin] = useState('');
  const [error, setError] = useState('');
  const [bioSupported, setBioSupported] = useState(false);
  const [bioBusy, setBioBusy] = useState(false);

  const [forgotMode, setForgotMode] = useState(false);
  const [verifiedEmail, setVerifiedEmail] = useState('');
  const [resetPin, setResetPin] = useState('');
  const [resetConfirm, setResetConfirm] = useState('');
  const [forgotBusy, setForgotBusy] = useState(false);

  useEffect(() => {
    let active = true;
    void isPlatformBiometricSupported().then((ok) => {
      if (active) setBioSupported(ok);
    });
    return () => {
      active = false;
    };
  }, []);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    const ok = await verifyPinFlexible(pin.trim(), pinHash);
    if (ok) {
      setError('');
      setPin('');
      onUnlock();
    } else {
      setError(t.invalidCredentialsMsg);
    }
  }

  async function handleBiometricUnlock() {
    if (!accountBiometricCredentialId) return;
    setError('');
    setBioBusy(true);
    try {
      const ok = await verifyPlatformBiometric(accountBiometricCredentialId);
      if (ok) {
        onUnlock();
      } else {
        setError(t.invalidCredentialsMsg);
      }
    } catch {
      setError(t.invalidCredentialsMsg);
    } finally {
      setBioBusy(false);
    }
  }

  async function handleVerifyGmail() {
    if (!onVerifyGmailForForgotPin) return;
    setError('');
    setForgotBusy(true);
    try {
      const res = await onVerifyGmailForForgotPin(accountEmail);
      if (!res.ok || !res.verifiedEmail) {
        setError(res.error || t.googleLoginFailedMsg);
        return;
      }
      setVerifiedEmail(res.verifiedEmail);
    } finally {
      setForgotBusy(false);
    }
  }

  async function handleResetSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (!onResetPinAfterGmailVerify) return;
    setError('');
    const p1 = resetPin.trim();
    const p2 = resetConfirm.trim();
    if (!isValidPinFormat(p1)) {
      setError(t.pinFormatError);
      return;
    }
    if (p1 !== p2) {
      setError(t.pinMismatchError);
      return;
    }
    setForgotBusy(true);
    try {
      const res = await onResetPinAfterGmailVerify(p1, verifiedEmail);
      if (!res.ok) {
        setError(res.error || t.pinFormatError);
        return;
      }
      setForgotMode(false);
      onUnlock();
    } finally {
      setForgotBusy(false);
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-[#0D2B5C]/95 p-4">
      <div className="w-full max-w-sm rounded-3xl bg-white p-6 text-center shadow-2xl space-y-3">
        <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-[#FFC400] text-[#0D2B5C]">
          <Lock className="h-7 w-7" />
        </div>
        <h2 className="text-lg font-extrabold text-[#0D2B5C]">{shopName}</h2>

        {!forgotMode ? (
          <form onSubmit={(e) => void handleSubmit(e)} className="space-y-3">
            <p className="text-xs text-gray-500">{t.pinSixToEightHint}</p>
            <input
              type="password"
              inputMode="numeric"
              autoFocus
              minLength={4}
              maxLength={8}
              value={pin}
              onChange={(e) => {
                setPin(e.target.value.replace(/\D/g, '').slice(0, 8));
                if (error) setError('');
              }}
              className="w-full rounded-xl border border-gray-300 px-4 py-3 text-center font-mono-num text-xl tracking-[0.4em] focus:border-[#1565C0] focus:outline-none"
            />
            {error && <p className="text-xs font-semibold text-red-600">{error}</p>}

            <button
              type="submit"
              className="w-full rounded-xl bg-[#1565C0] py-3 text-sm font-bold text-white hover:bg-[#0D2B5C]"
            >
              {t.unlock}
            </button>

            {bioSupported && biometricEnabled && accountBiometricCredentialId && (
              <button
                type="button"
                disabled={bioBusy}
                onClick={() => void handleBiometricUnlock()}
                className="flex w-full items-center justify-center gap-2 rounded-xl border border-blue-200 bg-blue-50 py-2.5 text-xs font-extrabold text-[#0D2B5C] hover:bg-blue-100 disabled:opacity-50"
              >
                <Fingerprint className="h-4 w-4 text-[#1565C0]" />
                <span>{bioBusy ? '...' : t.biometricUnlockBtn}</span>
              </button>
            )}

            {onVerifyGmailForForgotPin && onResetPinAfterGmailVerify && (
              <button
                type="button"
                onClick={() => {
                  setError('');
                  setVerifiedEmail('');
                  setResetPin('');
                  setResetConfirm('');
                  setForgotMode(true);
                }}
                className="inline-flex items-center gap-1 text-xs font-bold text-[#1565C0] hover:underline"
              >
                <HelpCircle className="h-3.5 w-3.5" />
                <span>{t.forgotPinBtn}</span>
              </button>
            )}
          </form>
        ) : (
          <div className="space-y-3 text-left text-xs">
            <div className="flex items-center justify-between">
              <span className="font-extrabold text-[#0D2B5C]">{t.forgotPinVerifyTitle}</span>
              <button
                type="button"
                onClick={() => {
                  setForgotMode(false);
                  setError('');
                }}
                className="rounded-full p-1 text-gray-500 hover:bg-gray-100"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            {!verifiedEmail ? (
              <>
                <p className="text-gray-600">{t.forgotPinVerifyDesc}</p>
                {error && <p className="font-semibold text-red-600">{error}</p>}
                <button
                  type="button"
                  disabled={forgotBusy}
                  onClick={() => void handleVerifyGmail()}
                  className="w-full rounded-xl bg-[#1565C0] py-2.5 font-extrabold text-white"
                >
                  {forgotBusy ? '...' : t.verifyWithGmailBtn}
                </button>
              </>
            ) : (
              <form onSubmit={(e) => void handleResetSubmit(e)} className="space-y-2.5">
                <p className="rounded-xl bg-emerald-50 px-3 py-1.5 font-bold text-emerald-800">
                  {verifiedEmail}
                </p>
                <input
                  type="password"
                  inputMode="numeric"
                  required
                  minLength={6}
                  maxLength={8}
                  value={resetPin}
                  onChange={(e) => setResetPin(e.target.value.replace(/\D/g, '').slice(0, 8))}
                  placeholder={t.newPinLabel}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
                />
                <input
                  type="password"
                  inputMode="numeric"
                  required
                  minLength={6}
                  maxLength={8}
                  value={resetConfirm}
                  onChange={(e) => setResetConfirm(e.target.value.replace(/\D/g, '').slice(0, 8))}
                  placeholder={t.confirmPinLabel}
                  className="w-full rounded-xl border border-gray-300 px-3 py-2 font-mono-num"
                />
                {error && <p className="font-semibold text-red-600">{error}</p>}
                <button
                  type="submit"
                  disabled={forgotBusy}
                  className="w-full rounded-xl bg-[#0E9F6E] py-2.5 font-extrabold text-white"
                >
                  {forgotBusy ? '...' : t.updatePinBtn}
                </button>
              </form>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
