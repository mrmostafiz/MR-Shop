import { useEffect, useRef, useState } from 'react';
import { Camera, X } from 'lucide-react';

interface Props {
  onDetected: (code: string) => void;
  onClose: () => void;
  title: string;
}

declare global {
  interface Window {
    BarcodeDetector?: new (opts?: { formats?: string[] }) => {
      detect: (source: HTMLVideoElement) => Promise<Array<{ rawValue?: string }>>;
    };
  }
}

export function BarcodeScannerModal({ onDetected, onClose, title }: Props) {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const [error, setError] = useState('');
  const [manualCode, setManualCode] = useState('');

  useEffect(() => {
    let stream: MediaStream | null = null;
    let rafId = 0;
    let active = true;

    async function start() {
      try {
        if (!navigator.mediaDevices?.getUserMedia) {
          setError('Camera API unavailable in this browser. Enter barcode manually below.');
          return;
        }
        stream = await navigator.mediaDevices.getUserMedia({
          video: { facingMode: 'environment' },
        });
        if (!active || !videoRef.current) return;
        videoRef.current.srcObject = stream;
        await videoRef.current.play();

        if (!window.BarcodeDetector) {
          setError('Live BarcodeDetector is not supported by this browser. Use a USB/Bluetooth scanner or type code below.');
          return;
        }

        const detector = new window.BarcodeDetector({
          formats: ['ean_13', 'ean_8', 'code_128', 'code_39', 'qr_code', 'upc_a'],
        });

        const scanFrame = async () => {
          if (!active || !videoRef.current) return;
          try {
            const results = await detector.detect(videoRef.current);
            const first = results.find((r) => r.rawValue && r.rawValue.trim().length > 0);
            if (first?.rawValue) {
              onDetected(first.rawValue.trim());
              return;
            }
          } catch {
            // ignore transient frame error
          }
          rafId = requestAnimationFrame(scanFrame);
        };
        rafId = requestAnimationFrame(scanFrame);
      } catch (err) {
        setError(err instanceof Error ? err.message : 'Camera permission denied');
      }
    }

    start();
    return () => {
      active = false;
      cancelAnimationFrame(rafId);
      stream?.getTracks().forEach((t) => t.stop());
    };
  }, [onDetected]);

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
      <div className="w-full max-w-md rounded-2xl bg-white p-5 shadow-2xl">
        <div className="mb-3 flex items-center justify-between">
          <div className="flex items-center gap-2 font-bold text-[#0D2B5C]">
            <Camera className="h-5 w-5 text-[#1565C0]" />
            <span>{title}</span>
          </div>
          <button
            onClick={onClose}
            className="rounded-full p-1.5 text-gray-500 hover:bg-gray-100"
            aria-label="Close"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="relative overflow-hidden rounded-xl bg-black aspect-video mb-3">
          <video ref={videoRef} playsInline muted className="h-full w-full object-cover" />
          <div className="pointer-events-none absolute inset-6 rounded-xl border-2 border-[#FFC400]/80" />
        </div>

        {error && (
          <p className="mb-3 rounded-lg bg-amber-50 px-3 py-2 text-xs text-amber-800">{error}</p>
        )}

        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (manualCode.trim()) onDetected(manualCode.trim());
          }}
          className="flex gap-2"
        >
          <input
            type="text"
            value={manualCode}
            onChange={(e) => setManualCode(e.target.value)}
            placeholder="Barcode / SKU..."
            className="flex-1 rounded-xl border border-gray-300 px-3 py-2 text-sm focus:border-[#1565C0] focus:outline-none"
          />
          <button
            type="submit"
            className="rounded-xl bg-[#1565C0] px-4 py-2 text-sm font-semibold text-white hover:bg-[#0D2B5C]"
          >
            OK
          </button>
        </form>
      </div>
    </div>
  );
}
