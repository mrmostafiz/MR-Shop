import { useEffect, useState } from 'react';
import { CheckCircle2, Cloud, ExternalLink, Loader2, XCircle } from 'lucide-react';
import {
  consumeGoogleRedirectForDesktopBridge,
  startGooglePopupForDesktopBridge,
  startGoogleRedirectForDesktopBridge,
} from '../sync/firebase';

const BRIDGE_SESSION_KEY = 'mr_shop_desktop_bridge_ctx';

interface Props {
  authState: string;
  desktopPort?: string | null;
  includeDriveScope?: boolean;
}

function resolveCallbackBase(rawPort?: string | null): string {
  if (!rawPort) return '';
  const portNum = Number(rawPort);
  if (!Number.isInteger(portNum) || portNum < 1 || portNum > 65535) {
    return '';
  }
  return `http://localhost:${portNum}`;
}

export function DesktopAuthBridge({ authState, desktopPort, includeDriveScope }: Props) {
  const [status, setStatus] = useState<'ready' | 'working' | 'success' | 'error'>('ready');
  const [message, setMessage] = useState('');

  const callbackBase = resolveCallbackBase(desktopPort);

  function submitFormFallback(tokens: { idToken: string | null; accessToken: string | null }) {
    const form = document.createElement('form');
    form.method = 'POST';
    form.action = `${callbackBase}/__desktop_auth_form`;

    const fields: Array<[string, string]> = [
      ['state', authState],
      ['idToken', tokens.idToken ?? ''],
      ['accessToken', tokens.accessToken ?? ''],
    ];
    for (const [name, value] of fields) {
      const input = document.createElement('input');
      input.type = 'hidden';
      input.name = name;
      input.value = value;
      form.appendChild(input);
    }
    document.body.appendChild(form);
    form.submit();
  }

  async function sendTokensToDesktop(tokens: { idToken: string | null; accessToken: string | null }) {
    sessionStorage.removeItem(BRIDGE_SESSION_KEY);

    if (!tokens.idToken && !tokens.accessToken) {
      throw new Error('Google Sign-In did not return an OAuth credential.');
    }

    try {
      const res = await fetch(`${callbackBase}/__desktop_auth_callback`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          state: authState,
          idToken: tokens.idToken,
          accessToken: tokens.accessToken,
        }),
      });
      const payload = (await res.json().catch(() => ({}))) as { ok?: boolean; error?: string };
      if (!res.ok || !payload.ok) {
        throw new Error(payload.error || 'Could not hand off Google session to MR Shop Desktop');
      }
      setStatus('success');
      setMessage('সংযুক্ত হয়েছে! এখন এই ট্যাবটি বন্ধ করে MR Shop ডেস্কটপ অ্যাপে ফিরে যান।');
      setTimeout(() => {
        try {
          window.close();
        } catch {
          // Ignore if browser blocks self-close
        }
      }, 1200);
    } catch (err) {
      // If fetch() to localhost was blocked by a browser privacy extension, use direct form POST fallback
      if (callbackBase && err instanceof TypeError) {
        submitFormFallback(tokens);
        return;
      }
      throw err;
    }
  }

  useEffect(() => {
    let active = true;
    consumeGoogleRedirectForDesktopBridge()
      .then(async (tokens) => {
        if (!active || !tokens) return;
        setStatus('working');
        await sendTokensToDesktop(tokens);
      })
      .catch((err) => {
        if (!active) return;
        setStatus('error');
        setMessage(err instanceof Error ? err.message : 'Google Sign-In failed');
      });
    return () => {
      active = false;
    };
  }, [authState, callbackBase]);

  async function handlePopupSignIn() {
    setStatus('working');
    setMessage('');
    try {
      const tokens = await startGooglePopupForDesktopBridge(Boolean(includeDriveScope));
      await sendTokensToDesktop(tokens);
    } catch (err) {
      setStatus('error');
      const raw = err instanceof Error ? err.message : 'Google Sign-In failed';
      setMessage(
        raw.includes('popup')
          ? 'ব্রাউজার পপ-আপ ব্লক করেছে অথবা বন্ধ হয়ে গেছে। আবার চেষ্টা করুন অথবা নিচের Redirect বাটনে ক্লিক করুন।'
          : raw
      );
    }
  }

  async function handleRedirectFallback() {
    setStatus('working');
    setMessage('');
    try {
      sessionStorage.setItem(
        BRIDGE_SESSION_KEY,
        JSON.stringify({
          state: authState,
          port: desktopPort ?? '',
          scope: includeDriveScope ? 'drive' : '',
        })
      );
      await startGoogleRedirectForDesktopBridge(Boolean(includeDriveScope));
    } catch (err) {
      sessionStorage.removeItem(BRIDGE_SESSION_KEY);
      setStatus('error');
      setMessage(err instanceof Error ? err.message : 'Redirect Sign-In failed');
    }
  }

  async function handleCancel() {
    sessionStorage.removeItem(BRIDGE_SESSION_KEY);
    await fetch(`${callbackBase}/__desktop_auth_cancel`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ state: authState }),
    }).catch(() => undefined);
    window.close();
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-[#F6F7FA] p-4">
      <div className="w-full max-w-md rounded-3xl border border-gray-200 bg-white p-6 shadow-xl space-y-4 text-center">
        <div className="mx-auto flex h-14 w-14 items-center justify-center rounded-2xl bg-[#FFC400] text-[#0D2B5C] shadow-sm">
          <Cloud className="h-7 w-7" />
        </div>

        <div className="space-y-1">
          <h1 className="text-lg font-extrabold text-[#0D2B5C]">MR Shop Desktop — Google Sign-In</h1>
          <p className="text-xs text-gray-600">
            পিসি অ্যাপের সাথে Firebase Cloud সংযুক্ত করতে নিচের বাটনে ক্লিক করে আপনার Google অ্যাকাউন্ট দিয়ে সাইন-ইন করুন।
          </p>
        </div>

        {status === 'success' ? (
          <div className="rounded-2xl bg-emerald-50 p-4 text-emerald-800 space-y-2">
            <CheckCircle2 className="mx-auto h-8 w-8 text-emerald-600" />
            <p className="text-xs font-bold">{message}</p>
          </div>
        ) : (
          <div className="space-y-2.5 pt-1">
            <button
              disabled={status === 'working'}
              onClick={handlePopupSignIn}
              className="flex w-full items-center justify-center gap-2 rounded-2xl bg-[#1565C0] px-4 py-3 text-sm font-bold text-white shadow-sm hover:bg-[#0D2B5C] disabled:opacity-60"
            >
              {status === 'working' ? (
                <Loader2 className="h-4 w-4 animate-spin" />
              ) : (
                <ExternalLink className="h-4 w-4" />
              )}
              <span>Google অ্যাকাউন্ট দিয়ে সাইন-ইন করুন</span>
            </button>

            {status === 'error' && (
              <>
                <div className="flex items-start gap-2 rounded-xl bg-red-50 p-3 text-left text-xs text-red-700">
                  <XCircle className="mt-0.5 h-4 w-4 shrink-0" />
                  <span>{message}</span>
                </div>
                <button
                  onClick={handleRedirectFallback}
                  className="w-full rounded-xl border border-[#1565C0] px-4 py-2 text-xs font-bold text-[#1565C0] hover:bg-blue-50"
                >
                  পপ-আপ কাজ না করলে Redirect দিয়ে লগইন করুন
                </button>
              </>
            )}

            <button
              onClick={handleCancel}
              className="w-full rounded-xl border border-gray-200 px-4 py-2 text-xs font-semibold text-gray-600 hover:bg-gray-50"
            >
              বাতিল করুন (Cancel)
            </button>
          </div>
        )}
      </div>
    </div>
  );
}
