import { useState } from 'react';
import { Lock } from 'lucide-react';
import { hashPin } from '../utils/backup';

interface Props {
  pinHash: string;
  shopName: string;
  enterPinLabel: string;
  unlockLabel: string;
  onUnlock: () => void;
}

export function LockOverlay({ pinHash, shopName, enterPinLabel, unlockLabel, onUnlock }: Props) {
  const [pin, setPin] = useState('');
  const [error, setError] = useState('');

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    const candidate = await hashPin(pin.trim());
    if (candidate === pinHash) {
      setError('');
      setPin('');
      onUnlock();
    } else {
      setError('Invalid PIN');
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-[#0D2B5C]/95 p-4">
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-sm rounded-3xl bg-white p-6 text-center shadow-2xl"
      >
        <div className="mx-auto mb-3 flex h-14 w-14 items-center justify-center rounded-2xl bg-[#FFC400] text-[#0D2B5C]">
          <Lock className="h-7 w-7" />
        </div>
        <h2 className="text-lg font-extrabold text-[#0D2B5C]">{shopName}</h2>
        <p className="mt-1 text-xs text-gray-500">{enterPinLabel}</p>

        <input
          type="password"
          inputMode="numeric"
          autoFocus
          maxLength={8}
          value={pin}
          onChange={(e) => setPin(e.target.value)}
          className="mt-4 w-full rounded-xl border border-gray-300 px-4 py-3 text-center font-mono-num text-xl tracking-[0.4em] focus:border-[#1565C0] focus:outline-none"
        />
        {error && <p className="mt-2 text-xs font-semibold text-red-600">{error}</p>}

        <button
          type="submit"
          className="mt-4 w-full rounded-xl bg-[#1565C0] py-3 text-sm font-bold text-white hover:bg-[#0D2B5C]"
        >
          {unlockLabel}
        </button>
      </form>
    </div>
  );
}
