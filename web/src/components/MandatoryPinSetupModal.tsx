import { useEffect, useState } from 'react';
import { AlertCircle, Eye, EyeOff, Fingerprint, ShieldCheck } from 'lucide-react';
import type { WebStrings } from '../i18n/strings';
import { isPlatformBiometricSupported } from '../utils/biometricWeb';
import { isValidPinFormat } from '../utils/passwordHash';

interface Props {
  accountName: string;
  accountEmail?: string;
  t: WebStrings;
  onComplete: (pin: string, enrollBiometric: boolean) => Promise<{ ok: boolean; error?: string }>;
}

export function MandatoryPinSetupModal({ accountName, accountEmail, t, onComplete }: Props) {
  const [pin, setPin] = useState('');
  const [confirmPin, setConfirmPin] = useState('');
  const [showPin, setShowPin] = useState(false);
  const [bioSupported, setBioSupported] = useState(false);
  const [enrollBiometric, setEnrollBiometric] = useState(false);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    void isPlatformBiometricSupported().then((supported) => {
      if (active) {
        setBioSupported(supported);
      }
    });
    return () => {
      active = false;
    };
  }, []);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    setError('');
    const cleanPin = pin.trim();
    const cleanConfirm = confirmPin.trim();

    if (!isValidPinFormat(cleanPin)) {
      setError(t.pinFormatError);
      return;
    }
    if (cleanPin !== cleanConfirm) {
      setError(t.pinMismatchError);
      return;
    }

    setSaving(true);
    try {
      const res = await onComplete(cleanPin, bioSupported && enrollBiometric);
      if (!res.ok) {
        setError(res.error === 'INVALID_PIN_FORMAT' ? t.pinFormatError : res.error || t.pinFormatError);
      }
    } finally {
      setSaving(false);
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-[#0D2B5C]/90 p-4 backdrop-blur-xs"
      role="dialog"
      aria-modal="true"
      aria-labelledby="mandatory-pin-title"
    >
      <form
        onSubmit={(e) => void handleSubmit(e)}
        className="w-full max-w-md rounded-3xl border border-gray-200 bg-white p-6 shadow-2xl space-y-4"
      >
        <div className="flex items-start gap-3">
          <div className="flex h-12 w-12 shrink-0 items-center justify-center rounded-2xl bg-[#FFC400] text-[#0D2B5C] shadow-xs">
            <ShieldCheck className="h-6 w-6" />
          </div>
          <div className="min-w-0">
            <h2 id="mandatory-pin-title" className="text-base font-extrabold text-[#0D2B5C]">
              {t.mandatoryPinTitle}
            </h2>
            <p className="mt-1 text-xs leading-relaxed text-gray-600">{t.mandatoryPinSubtitle}</p>
            <p className="mt-1.5 truncate text-[11px] font-bold text-[#1565C0]">
              {accountName}
              {accountEmail ? ` (${accountEmail})` : ''}
            </p>
          </div>
        </div>

        <div className="space-y-3">
          <div>
            <label className="mb-1 block text-xs font-bold text-gray-700">
              {t.pinSixToEightHint}
            </label>
            <div className="relative">
              <input
                type={showPin ? 'text' : 'password'}
                inputMode="numeric"
                autoFocus
                required
                minLength={6}
                maxLength={8}
                data-testid="mandatory-pin-input"
                value={pin}
                onChange={(e) => {
                  setPin(e.target.value.replace(/\D/g, '').slice(0, 8));
                  if (error) setError('');
                }}
                placeholder="••••••"
                className="w-full rounded-xl border border-gray-300 py-2.5 pl-4 pr-10 font-mono-num text-lg tracking-[0.35em] text-[#0D2B5C] focus:border-[#1565C0] focus:outline-none"
              />
              <button
                type="button"
                onClick={() => setShowPin((s) => !s)}
                aria-label="Toggle PIN visibility"
                className="absolute right-2.5 top-1/2 -translate-y-1/2 rounded-lg p-1 text-gray-400 hover:text-gray-700"
              >
                {showPin ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
              </button>
            </div>
          </div>

          <div>
            <label className="mb-1 block text-xs font-bold text-gray-700">
              {t.confirmPinLabel}
            </label>
            <input
              type={showPin ? 'text' : 'password'}
              inputMode="numeric"
              required
              minLength={6}
              maxLength={8}
              data-testid="mandatory-pin-confirm-input"
              value={confirmPin}
              onChange={(e) => {
                setConfirmPin(e.target.value.replace(/\D/g, '').slice(0, 8));
                if (error) setError('');
              }}
              placeholder="••••••"
              className="w-full rounded-xl border border-gray-300 px-4 py-2.5 font-mono-num text-lg tracking-[0.35em] text-[#0D2B5C] focus:border-[#1565C0] focus:outline-none"
            />
          </div>

          {bioSupported && (
            <label className="flex cursor-pointer items-center gap-2.5 rounded-2xl border border-blue-100 bg-blue-50/70 px-3.5 py-2.5 text-xs font-semibold text-[#0D2B5C]">
              <input
                type="checkbox"
                checked={enrollBiometric}
                onChange={(e) => setEnrollBiometric(e.target.checked)}
                className="h-4 w-4 rounded accent-[#1565C0]"
              />
              <Fingerprint className="h-4 w-4 shrink-0 text-[#1565C0]" />
              <span>{t.enableBiometricOnLoginLabel}</span>
            </label>
          )}
        </div>

        {error && (
          <div className="flex items-center gap-2 rounded-xl border border-red-200 bg-red-50 px-3 py-2.5 text-xs font-semibold text-[#E02424]">
            <AlertCircle className="h-4 w-4 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        <button
          type="submit"
          disabled={saving}
          data-testid="mandatory-pin-submit"
          className="w-full rounded-xl bg-[#1565C0] py-3 text-sm font-extrabold text-white shadow-sm transition hover:bg-[#0D2B5C] disabled:opacity-60"
        >
          {saving ? '...' : t.savePinAndContinueBtn}
        </button>
      </form>
    </div>
  );
}
