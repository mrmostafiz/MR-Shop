import { useEffect, useRef, useState } from 'react';
import { BrowserMultiFormatReader, type IScannerControls } from '@zxing/browser';
import { BarcodeFormat, DecodeHintType } from '@zxing/library';
import {
  AlertCircle,
  Camera,
  CheckCircle2,
  Flashlight,
  RefreshCcw,
  ShoppingCart,
  X,
  ZoomIn,
} from 'lucide-react';
import type { WebStrings } from '../i18n/strings';

interface Props {
  onDetected: (code: string, keepOpen: boolean) => void;
  onClose: () => void;
  title: string;
  t: WebStrings;
  continuousDefault?: boolean;
  cartCount?: number;
  cartTotalFormatted?: string;
  lastFeedback?: { ok: boolean; text: string } | null;
}

declare global {
  interface Window {
    BarcodeDetector?: new (opts?: { formats?: string[] }) => {
      detect: (source: HTMLVideoElement) => Promise<Array<{ rawValue?: string }>>;
    };
  }
}

interface ExtendedTrackCapabilities extends MediaTrackCapabilities {
  torch?: boolean;
  zoom?: { min: number; max: number; step?: number };
  focusMode?: string[];
}

function cleanBarcodeValue(raw: string): string {
  return raw
    .replace(/[\u0000-\u0009\u000B\u000C\u000E-\u001C\u001E-\u001F\u007F]/g, '')
    .trim();
}

export function BarcodeScannerModal({
  onDetected,
  onClose,
  title,
  t,
  continuousDefault = true,
  cartCount = 0,
  cartTotalFormatted,
  lastFeedback,
}: Props) {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const videoTrackRef = useRef<MediaStreamTrack | null>(null);
  const onDetectedRef = useRef(onDetected);
  onDetectedRef.current = onDetected;

  const [continuousMode, setContinuousMode] = useState(continuousDefault);
  const continuousModeRef = useRef(continuousMode);
  continuousModeRef.current = continuousMode;

  const [error, setError] = useState('');
  const [manualCode, setManualCode] = useState('');
  const [scanFlash, setScanFlash] = useState(false);
  const [videoDevices, setVideoDevices] = useState<MediaDeviceInfo[]>([]);
  const [selectedDeviceId, setSelectedDeviceId] = useState<string>('');
  const [supportsTorch, setSupportsTorch] = useState(false);
  const [torchOn, setTorchOn] = useState(false);
  const [zoomRange, setZoomRange] = useState<{ min: number; max: number } | null>(null);
  const [zoomedIn, setZoomedIn] = useState(false);

  const lastDetectionRef = useRef<{ code: string; at: number }>({ code: '', at: 0 });

  useEffect(() => {
    let stream: MediaStream | null = null;
    let rafId = 0;
    let zxingControls: IScannerControls | null = null;
    let active = true;

    function handleRawDetection(raw: string) {
      const code = cleanBarcodeValue(raw);
      if (!code || !active) return;

      const now = Date.now();
      const prev = lastDetectionRef.current;
      if (continuousModeRef.current) {
        if (prev.code === code && now - prev.at < 1400) {
          return;
        }
        lastDetectionRef.current = { code, at: now };
        setScanFlash(true);
        window.setTimeout(() => setScanFlash(false), 380);
        if (typeof navigator !== 'undefined' && navigator.vibrate) {
          navigator.vibrate(45);
        }
        onDetectedRef.current(code, true);
      } else {
        active = false;
        setScanFlash(true);
        if (typeof navigator !== 'undefined' && navigator.vibrate) {
          navigator.vibrate(45);
        }
        onDetectedRef.current(code, false);
      }
    }

    async function start() {
      setError('');
      setSupportsTorch(false);
      setTorchOn(false);
      setZoomRange(null);
      setZoomedIn(false);

      try {
        if (!navigator.mediaDevices?.getUserMedia) {
          setError('Camera API unavailable in this browser. Enter QR / barcode manually below.');
          return;
        }

        const hdVideo: MediaTrackConstraints = selectedDeviceId
          ? {
              deviceId: { exact: selectedDeviceId },
              width: { ideal: 1280 },
              height: { ideal: 720 },
            }
          : {
              facingMode: { ideal: 'environment' },
              width: { ideal: 1280 },
              height: { ideal: 720 },
            };

        stream = await navigator.mediaDevices.getUserMedia({ video: hdVideo });
        if (!active || !videoRef.current) {
          stream.getTracks().forEach((tr) => tr.stop());
          return;
        }

        const primaryTrack = stream.getVideoTracks()[0] ?? null;
        videoTrackRef.current = primaryTrack;

        if (primaryTrack && typeof primaryTrack.getCapabilities === 'function') {
          try {
            const caps = primaryTrack.getCapabilities() as ExtendedTrackCapabilities;
            setSupportsTorch(Boolean(caps.torch));
            if (caps.zoom && caps.zoom.max > caps.zoom.min) {
              setZoomRange({ min: caps.zoom.min, max: caps.zoom.max });
            }
            if (Array.isArray(caps.focusMode) && caps.focusMode.includes('continuous')) {
              await primaryTrack.applyConstraints({
                advanced: [{ focusMode: 'continuous' } as MediaTrackConstraintSet],
              });
            }
          } catch {
            // Optional track enhancements not supported on all browsers
          }
        }

        videoRef.current.srcObject = stream;
        await videoRef.current.play();

        if (navigator.mediaDevices.enumerateDevices) {
          navigator.mediaDevices
            .enumerateDevices()
            .then((all) => {
              if (!active) return;
              const cams = all.filter((d) => d.kind === 'videoinput');
              setVideoDevices((prev) => (prev.length === cams.length ? prev : cams));
            })
            .catch(() => undefined);
        }

        if (window.BarcodeDetector) {
          const detector = new window.BarcodeDetector({
            formats: [
              'qr_code',
              'ean_13',
              'ean_8',
              'code_128',
              'code_39',
              'code_93',
              'itf',
              'codabar',
              'data_matrix',
              'upc_a',
              'upc_e',
            ],
          });

          const scanFrame = async () => {
            if (!active || !videoRef.current) return;
            try {
              if (videoRef.current.readyState >= 2) {
                const results = await detector.detect(videoRef.current);
                const first = results.find((r) => r.rawValue && r.rawValue.trim().length > 0);
                if (first?.rawValue) {
                  handleRawDetection(first.rawValue);
                  if (!active) return;
                }
              }
            } catch {
              // ignore transient frame error
            }
            rafId = requestAnimationFrame(scanFrame);
          };
          rafId = requestAnimationFrame(scanFrame);
        } else {
          const hints = new Map<DecodeHintType, unknown>();
          hints.set(DecodeHintType.TRY_HARDER, true);
          hints.set(DecodeHintType.POSSIBLE_FORMATS, [
            BarcodeFormat.QR_CODE,
            BarcodeFormat.EAN_13,
            BarcodeFormat.EAN_8,
            BarcodeFormat.CODE_128,
            BarcodeFormat.CODE_39,
            BarcodeFormat.CODE_93,
            BarcodeFormat.ITF,
            BarcodeFormat.CODABAR,
            BarcodeFormat.DATA_MATRIX,
            BarcodeFormat.UPC_A,
            BarcodeFormat.UPC_E,
          ]);
          const reader = new BrowserMultiFormatReader(hints, {
            delayBetweenScanAttempts: 120,
          });
          zxingControls = reader.scan(videoRef.current, (result) => {
            if (result && active) {
              const text = result.getText();
              if (text && text.trim().length > 0) {
                handleRawDetection(text);
              }
            }
          });
        }
      } catch (err) {
        setError(err instanceof Error ? err.message : 'Camera permission denied');
      }
    }

    start();
    return () => {
      active = false;
      cancelAnimationFrame(rafId);
      try {
        zxingControls?.stop();
      } catch {
        // ignore stop errors
      }
      stream?.getTracks().forEach((tr) => tr.stop());
      videoTrackRef.current = null;
    };
  }, [selectedDeviceId]);

  async function toggleTorch() {
    const track = videoTrackRef.current;
    if (!track || !supportsTorch) return;
    const next = !torchOn;
    try {
      await track.applyConstraints({
        advanced: [{ torch: next } as MediaTrackConstraintSet],
      });
      setTorchOn(next);
    } catch {
      // ignore unsupported constraint change
    }
  }

  async function toggleZoom() {
    const track = videoTrackRef.current;
    if (!track || !zoomRange) return;
    const nextZoomed = !zoomedIn;
    const target = nextZoomed
      ? Math.min(zoomRange.max, Math.max(zoomRange.min, zoomRange.min + (zoomRange.max - zoomRange.min) * 0.45))
      : zoomRange.min;
    try {
      await track.applyConstraints({
        advanced: [{ zoom: target } as MediaTrackConstraintSet],
      });
      setZoomedIn(nextZoomed);
    } catch {
      // ignore unsupported zoom change
    }
  }

  function handleCycleCamera() {
    if (videoDevices.length < 2) return;
    const currentIdx = videoDevices.findIndex((d) => d.deviceId === selectedDeviceId);
    const nextIdx = (currentIdx + 1) % videoDevices.length;
    setSelectedDeviceId(videoDevices[nextIdx].deviceId);
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4">
      <div className="w-full max-w-md overflow-hidden rounded-2xl bg-white shadow-2xl">
        <div className="flex items-center justify-between bg-[#0D2B5C] px-4 py-3 text-white">
          <div className="flex items-center gap-2 font-bold text-sm">
            <Camera className="h-4 w-4 text-[#FFC400]" />
            <span>{title}</span>
          </div>
          <div className="flex items-center gap-1.5">
            <button
              type="button"
              onClick={() => setContinuousMode((v) => !v)}
              className={`rounded-full px-2.5 py-1 text-[11px] font-bold transition ${
                continuousMode
                  ? 'bg-[#FFC400] text-[#0D2B5C]'
                  : 'bg-white/15 text-white hover:bg-white/25'
              }`}
            >
              {t.continuousScanLabel}
            </button>
            {supportsTorch && (
              <button
                type="button"
                onClick={() => void toggleTorch()}
                title={t.torchLabel}
                aria-label={t.torchLabel}
                className={`rounded-full p-1.5 transition ${
                  torchOn ? 'bg-[#FFC400] text-[#0D2B5C]' : 'text-white/90 hover:bg-white/15'
                }`}
              >
                <Flashlight className="h-4 w-4" />
              </button>
            )}
            {zoomRange && (
              <button
                type="button"
                onClick={() => void toggleZoom()}
                className={`rounded-full px-2 py-0.5 text-[11px] font-bold transition ${
                  zoomedIn ? 'bg-[#FFC400] text-[#0D2B5C]' : 'bg-white/15 text-white hover:bg-white/25'
                }`}
              >
                <ZoomIn className="inline h-3 w-3 mr-0.5" />
                {zoomedIn ? '2x' : '1x'}
              </button>
            )}
            {videoDevices.length > 1 && (
              <button
                type="button"
                onClick={handleCycleCamera}
                title={t.switchCameraLabel}
                aria-label={t.switchCameraLabel}
                className="rounded-full p-1.5 text-white/90 hover:bg-white/15"
              >
                <RefreshCcw className="h-4 w-4" />
              </button>
            )}
            <button
              type="button"
              onClick={onClose}
              className="rounded-full p-1.5 text-white/90 hover:bg-white/15"
              aria-label={t.close}
            >
              <X className="h-4 w-4" />
            </button>
          </div>
        </div>

        <div className="p-4 space-y-3">
          <div className="relative overflow-hidden rounded-xl bg-black aspect-video">
            <video ref={videoRef} playsInline muted className="h-full w-full object-cover" />
            <div
              className={`pointer-events-none absolute inset-6 rounded-xl border-2 transition-colors ${
                scanFlash ? 'border-emerald-400 shadow-[0_0_0_2px_rgba(16,185,129,0.5)]' : 'border-[#FFC400]/85'
              }`}
            />
            {!error && (
              <div className="pointer-events-none absolute inset-x-3 bottom-2 flex justify-center">
                {lastFeedback ? (
                  <span
                    className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-[11px] font-bold text-white shadow ${
                      lastFeedback.ok ? 'bg-[#0E9F6E]' : 'bg-[#E02424]'
                    }`}
                  >
                    {lastFeedback.ok ? (
                      <CheckCircle2 className="h-3.5 w-3.5 shrink-0" />
                    ) : (
                      <AlertCircle className="h-3.5 w-3.5 shrink-0" />
                    )}
                    <span className="truncate max-w-[260px]">{lastFeedback.text}</span>
                  </span>
                ) : (
                  <span className="rounded-full bg-black/65 px-3 py-1 text-[11px] font-medium text-white">
                    {t.scanReadyHint}
                  </span>
                )}
              </div>
            )}
          </div>

          {error && (
            <p className="rounded-lg bg-amber-50 px-3 py-2 text-xs text-amber-800">{error}</p>
          )}

          {continuousMode && cartCount > 0 && (
            <button
              type="button"
              onClick={onClose}
              className="flex w-full items-center justify-center gap-2 rounded-xl bg-[#1565C0] py-2.5 text-xs font-extrabold text-white shadow-sm hover:bg-[#0D2B5C]"
            >
              <ShoppingCart className="h-4 w-4" />
              <span>
                {t.doneAndViewCart} ({cartCount}
                {cartTotalFormatted ? ` • ${cartTotalFormatted}` : ''})
              </span>
            </button>
          )}

          <form
            onSubmit={(e) => {
              e.preventDefault();
              const clean = cleanBarcodeValue(manualCode);
              if (clean) {
                onDetected(clean, continuousMode);
                setManualCode('');
              }
            }}
            className="flex gap-2"
          >
            <input
              type="text"
              value={manualCode}
              onChange={(e) => setManualCode(e.target.value)}
              placeholder="QR / Barcode / SKU..."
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
    </div>
  );
}
