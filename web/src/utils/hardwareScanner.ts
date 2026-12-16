export interface ScannerEventInput {
  key: string;
  timestampMs: number;
  ctrlKey?: boolean;
  altKey?: boolean;
  metaKey?: boolean;
}

export interface ScannerStateMachineOptions {
  maxInterKeyMs?: number;
  minLength?: number;
  onBarcode: (barcode: string) => void;
}

export function createScannerStateMachine(options: ScannerStateMachineOptions) {
  const maxInterKeyMs = options.maxInterKeyMs ?? 50;
  const minLength = options.minLength ?? 3;
  let buffer = '';
  let lastKeyAt = 0;

  const reset = () => {
    buffer = '';
    lastKeyAt = 0;
  };

  return {
    reset,
    feed(ev: ScannerEventInput): string | null {
      if (ev.ctrlKey || ev.altKey || ev.metaKey) {
        return null;
      }

      const gap = lastKeyAt > 0 ? ev.timestampMs - lastKeyAt : 0;
      if (lastKeyAt > 0 && gap > maxInterKeyMs) {
        buffer = '';
      }

      if (ev.key === 'Enter' || ev.key === 'Tab') {
        const scanned = buffer.trim();
        reset();
        if (scanned.length >= minLength) {
          options.onBarcode(scanned);
          return scanned;
        }
        return null;
      }

      if (ev.key.length === 1) {
        buffer += ev.key;
        lastKeyAt = ev.timestampMs;
        if (buffer.length > 64) {
          buffer = buffer.slice(-64);
        }
      }
      return null;
    },
  };
}

export function playScanBeep(): void {
  try {
    const AudioCtx =
      window.AudioContext ||
      (window as unknown as { webkitAudioContext?: typeof AudioContext }).webkitAudioContext;
    if (!AudioCtx) return;
    const ctx = new AudioCtx();
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = 'sine';
    osc.frequency.setValueAtTime(1480, ctx.currentTime);
    gain.gain.setValueAtTime(0.08, ctx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.001, ctx.currentTime + 0.09);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + 0.09);
    setTimeout(() => {
      ctx.close().catch(() => undefined);
    }, 200);
  } catch {
    // Ignore audio context autoplay restrictions
  }
}

export interface HidScannerStatus {
  supported: boolean;
  pairedCount: number;
  deviceNames: string[];
}

export async function queryHidScannerSupport(): Promise<HidScannerStatus> {
  try {
    const navHid = (
      navigator as unknown as {
        hid?: { getDevices: () => Promise<Array<{ productName?: string }>> };
      }
    ).hid;
    if (!navHid || typeof navHid.getDevices !== 'function') {
      return { supported: false, pairedCount: 0, deviceNames: [] };
    }
    const devs = await navHid.getDevices();
    return {
      supported: true,
      pairedCount: devs.length,
      deviceNames: devs.map((d) => d.productName || 'USB HID Scanner').slice(0, 4),
    };
  } catch {
    return { supported: false, pairedCount: 0, deviceNames: [] };
  }
}

/**
 * Attaches a global USB / Bluetooth HID keyboard-wedge barcode scanner listener.
 * Rapid HID bursts (< 50ms per key, ending with Enter/Tab) emit scanned barcodes cleanly
 * without interfering with slow human typing inside inputs.
 */
export function attachHardwareBarcodeScanner(params: {
  enabled: boolean;
  onBarcode: (barcode: string) => void;
}): () => void {
  if (!params.enabled || typeof window === 'undefined') {
    return () => undefined;
  }

  let humanBurstCount = 0;
  let lastTap = 0;

  const machine = createScannerStateMachine({
    maxInterKeyMs: 50,
    minLength: 3,
    onBarcode: (code) => {
      playScanBeep();
      params.onBarcode(code);
    },
  });

  const handleKeyDown = (e: KeyboardEvent) => {
    const target = e.target as HTMLElement | null;
    const tag = target?.tagName?.toUpperCase() ?? '';
    const isPosSearchInput =
      target instanceof HTMLInputElement && target.dataset.posBarcodeInput === 'true';

    // Let normal modals/forms (other than the POS barcode search box) handle manual text entry
    if (!isPosSearchInput && (tag === 'TEXTAREA' || tag === 'SELECT' || tag === 'INPUT')) {
      return;
    }

    const now = performance.now();
    const dt = lastTap > 0 ? now - lastTap : 999;
    lastTap = now;
    if (e.key.length === 1 && dt <= 50) {
      humanBurstCount++;
    } else if (e.key.length === 1) {
      humanBurstCount = 1;
    }

    const emitted = machine.feed({
      key: e.key,
      timestampMs: now,
      ctrlKey: e.ctrlKey,
      altKey: e.altKey,
      metaKey: e.metaKey,
    });

    if (emitted && isPosSearchInput) {
      e.preventDefault();
      humanBurstCount = 0;
    } else if (emitted && humanBurstCount >= 3) {
      e.preventDefault();
      humanBurstCount = 0;
    }
  };

  const handleBlur = () => {
    machine.reset();
    humanBurstCount = 0;
    lastTap = 0;
  };

  window.addEventListener('keydown', handleKeyDown, true);
  window.addEventListener('blur', handleBlur);
  return () => {
    window.removeEventListener('keydown', handleKeyDown, true);
    window.removeEventListener('blur', handleBlur);
  };
}
