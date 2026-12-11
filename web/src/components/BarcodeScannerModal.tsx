import { useEffect, useRef, useState } from 'react';
import { BrowserMultiFormatReader, type IScannerControls } from '@zxing/browser';
import {
  BarcodeFormat,
  BinaryBitmap,
  DecodeHintType,
  GlobalHistogramBinarizer,
  HybridBinarizer,
  MultiFormatReader,
  RGBLuminanceSource,
} from '@zxing/library';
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
  onCandidatesDetected?: (codes: string[], keepOpen: boolean) => void;
  onClose: () => void;
  title: string;
  t: WebStrings;
  continuousDefault?: boolean;
  cartCount?: number;
  cartTotalFormatted?: string;
  cartItems?: Array<{ uuid: string; name: string; quantity: number; lineTotal: string }>;
  lastFeedback?: { ok: boolean; text: string } | null;
}

interface DetectedBarcodeItem {
  rawValue?: string;
  format?: string;
  boundingBox?: { x: number; y: number; width: number; height: number };
}

declare global {
  interface Window {
    BarcodeDetector?: new (opts?: { formats?: string[] }) => {
      detect: (source: HTMLVideoElement | HTMLCanvasElement) => Promise<DetectedBarcodeItem[]>;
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

const RETAIL_1D_FORMATS = new Set([
  'ean_13',
  'ean_8',
  'upc_a',
  'upc_e',
  'code_128',
  'code_39',
  'code_93',
  'itf',
  'codabar',
]);

function sortBarcodeDetectorResults(
  results: DetectedBarcodeItem[],
  frameWidth: number,
  frameHeight: number
): string[] {
  const cx = frameWidth / 2;
  const cy = frameHeight / 2;
  const scored = results
    .map((r) => {
      const value = cleanBarcodeValue(r.rawValue ?? '');
      if (!value) return null;
      const isUrl = /^https?:\/\//i.test(value);
      const is1D = r.format ? RETAIL_1D_FORMATS.has(r.format.toLowerCase()) : !isUrl;
      const box = r.boundingBox;
      const dx = box ? box.x + box.width / 2 - cx : 0;
      const dy = box ? box.y + box.height / 2 - cy : 0;
      const distSq = dx * dx + dy * dy;
      const priority = (isUrl ? 4 : 0) + (is1D ? 0 : 1);
      return { value, priority, distSq };
    })
    .filter((item): item is { value: string; priority: number; distSq: number } => item !== null)
    .sort((a, b) => a.priority - b.priority || a.distSq - b.distSq);

  return Array.from(new Set(scored.map((s) => s.value)));
}

function createZxingReader(): MultiFormatReader {
  const hints = new Map<DecodeHintType, unknown>();
  hints.set(DecodeHintType.TRY_HARDER, true);
  hints.set(DecodeHintType.POSSIBLE_FORMATS, [
    BarcodeFormat.EAN_13,
    BarcodeFormat.EAN_8,
    BarcodeFormat.UPC_A,
    BarcodeFormat.UPC_E,
    BarcodeFormat.CODE_128,
    BarcodeFormat.CODE_39,
    BarcodeFormat.CODE_93,
    BarcodeFormat.ITF,
    BarcodeFormat.CODABAR,
    BarcodeFormat.QR_CODE,
    BarcodeFormat.DATA_MATRIX,
  ]);
  const reader = new MultiFormatReader();
  reader.setHints(hints);
  return reader;
}

function decodeCenterCropWithZxing(
  video: HTMLVideoElement,
  canvas: HTMLCanvasElement,
  reader: MultiFormatReader
): string | null {
  const vw = video.videoWidth;
  const vh = video.videoHeight;
  if (!vw || !vh) return null;

  const cropW = Math.max(160, Math.floor(vw * 0.84));
  const cropH = Math.max(120, Math.floor(vh * 0.58));
  const sx = Math.max(0, Math.floor((vw - cropW) / 2));
  const sy = Math.max(0, Math.floor((vh - cropH) / 2));
  const targetW = Math.min(cropW, 960);
  const targetH = Math.max(100, Math.round((cropH / cropW) * targetW));

  canvas.width = targetW;
  canvas.height = targetH;
  const ctx = canvas.getContext('2d', { willReadFrequently: true });
  if (!ctx) return null;
  ctx.drawImage(video, sx, sy, cropW, cropH, 0, 0, targetW, targetH);

  const imgData = ctx.getImageData(0, 0, targetW, targetH);
  const pixels = imgData.data;
  const luminances = new Int32Array(targetW * targetH);
  for (let i = 0, p = 0; i < luminances.length; i++, p += 4) {
    luminances[i] = (pixels[p] << 16) | (pixels[p + 1] << 8) | pixels[p + 2];
  }

  try {
    const source = new RGBLuminanceSource(luminances, targetW, targetH);
    try {
      const res = reader.decodeWithState(new BinaryBitmap(new HybridBinarizer(source)));
      const text = cleanBarcodeValue(res.getText());
      if (text) return text;
    } catch {
      // Fallback to GlobalHistogramBinarizer for low-contrast / curved labels
    }
    try {
      const res = reader.decodeWithState(new BinaryBitmap(new GlobalHistogramBinarizer(source)));
      const text = cleanBarcodeValue(res.getText());
      if (text) return text;
    } catch {
      // ignore if rotated needed
    }
    if (source.isRotateSupported()) {
      try {
        const rotated = source.rotateCounterClockwise();
        const res = reader.decodeWithState(new BinaryBitmap(new HybridBinarizer(rotated)));
        const text = cleanBarcodeValue(res.getText());
        if (text) return text;
      } catch {
        // ignore miss
      }
    }
  } finally {
    reader.reset();
  }
  return null;
}

export function BarcodeScannerModal({
  onDetected,
  onCandidatesDetected,
  onClose,
  title,
  t,
  continuousDefault = false,
  cartCount = 0,
  cartTotalFormatted,
  cartItems,
  lastFeedback,
}: Props) {
  const videoRef = useRef<HTMLVideoElement | null>(null);
  const videoTrackRef = useRef<MediaStreamTrack | null>(null);
  const onDetectedRef = useRef(onDetected);
  onDetectedRef.current = onDetected;
  const onCandidatesRef = useRef(onCandidatesDetected);
  onCandidatesRef.current = onCandidatesDetected;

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

  const recentDetectionsRef = useRef<Map<string, number>>(new Map());

  useEffect(() => {
    let stream: MediaStream | null = null;
    let rafId = 0;
    let fallbackTimerId = 0;
    let zxingControls: IScannerControls | null = null;
    let active = true;
    const cropCanvas = document.createElement('canvas');
    const zxingReader = createZxingReader();
    let lastZxingCropAt = 0;

    function dispatchCandidates(rawList: string[]) {
      const cleaned = Array.from(
        new Set(rawList.map(cleanBarcodeValue).filter((c) => c.length > 0))
      );
      if (cleaned.length === 0 || !active) return;

      const now = Date.now();
      if (continuousModeRef.current) {
        const fresh = cleaned.filter((code) => {
          const prevAt = recentDetectionsRef.current.get(code) ?? 0;
          return now - prevAt >= 1400;
        });
        if (fresh.length === 0) return;

        for (const c of fresh) {
          recentDetectionsRef.current.set(c, now);
        }
        if (recentDetectionsRef.current.size > 40) {
          for (const [k, ts] of recentDetectionsRef.current.entries()) {
            if (now - ts > 5000) recentDetectionsRef.current.delete(k);
          }
        }
        setScanFlash(true);
        window.setTimeout(() => setScanFlash(false), 380);
        if (typeof navigator !== 'undefined' && navigator.vibrate) {
          navigator.vibrate(45);
        }
        if (onCandidatesRef.current) {
          onCandidatesRef.current(fresh, true);
        } else {
          onDetectedRef.current(fresh[0], true);
        }
      } else {
        active = false;
        setScanFlash(true);
        if (typeof navigator !== 'undefined' && navigator.vibrate) {
          navigator.vibrate(45);
        }
        if (onCandidatesRef.current) {
          onCandidatesRef.current(cleaned, false);
        } else {
          onDetectedRef.current(cleaned[0], false);
        }
      }
    }

    async function start() {
      setError('');
      setSupportsTorch(false);
      setTorchOn(false);
      setZoomRange(null);
      setZoomedIn(false);
      recentDetectionsRef.current.clear();

      try {
        if (!navigator.mediaDevices?.getUserMedia) {
          setError('Camera API unavailable in this browser. Enter QR / barcode manually below.');
          return;
        }

        const fullHdVideo: MediaTrackConstraints = selectedDeviceId
          ? {
              deviceId: { exact: selectedDeviceId },
              width: { ideal: 1920 },
              height: { ideal: 1080 },
            }
          : {
              facingMode: { ideal: 'environment' },
              width: { ideal: 1920 },
              height: { ideal: 1080 },
            };

        try {
          stream = await navigator.mediaDevices.getUserMedia({ video: fullHdVideo });
        } catch {
          const hdFallback: MediaTrackConstraints = selectedDeviceId
            ? { deviceId: { exact: selectedDeviceId }, width: { ideal: 1280 }, height: { ideal: 720 } }
            : { facingMode: { ideal: 'environment' }, width: { ideal: 1280 }, height: { ideal: 720 } };
          stream = await navigator.mediaDevices.getUserMedia({ video: hdFallback });
        }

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
              'ean_13',
              'ean_8',
              'upc_a',
              'upc_e',
              'code_128',
              'code_39',
              'code_93',
              'itf',
              'codabar',
              'qr_code',
              'data_matrix',
            ],
          });

          let lastDetectAt = 0;
          const scanFrame = async () => {
            if (!active || !videoRef.current) return;
            const now = Date.now();
            if (document.hidden || now - lastDetectAt < 75) {
              rafId = requestAnimationFrame(scanFrame);
              return;
            }
            lastDetectAt = now;
            try {
              const v = videoRef.current;
              if (v.readyState >= 2 && v.videoWidth > 0) {
                const results = await detector.detect(v);
                const ordered = sortBarcodeDetectorResults(results, v.videoWidth, v.videoHeight);
                if (ordered.length > 0) {
                  dispatchCandidates(ordered);
                  if (!active) return;
                } else if (now - lastZxingCropAt >= 260) {
                  lastZxingCropAt = now;
                  const zxingHit = decodeCenterCropWithZxing(v, cropCanvas, zxingReader);
                  if (zxingHit) {
                    dispatchCandidates([zxingHit]);
                    if (!active) return;
                  }
                }
              }
            } catch {
              // ignore transient frame error
            }
            if (active) {
              rafId = requestAnimationFrame(scanFrame);
            }
          };
          rafId = requestAnimationFrame(scanFrame);
        } else {
          const hints = new Map<DecodeHintType, unknown>();
          hints.set(DecodeHintType.TRY_HARDER, true);
          hints.set(DecodeHintType.POSSIBLE_FORMATS, [
            BarcodeFormat.EAN_13,
            BarcodeFormat.EAN_8,
            BarcodeFormat.UPC_A,
            BarcodeFormat.UPC_E,
            BarcodeFormat.CODE_128,
            BarcodeFormat.CODE_39,
            BarcodeFormat.CODE_93,
            BarcodeFormat.ITF,
            BarcodeFormat.CODABAR,
            BarcodeFormat.QR_CODE,
            BarcodeFormat.DATA_MATRIX,
          ]);
          const reader = new BrowserMultiFormatReader(hints, {
            delayBetweenScanAttempts: 120,
          });
          zxingControls = reader.scan(videoRef.current, (result) => {
            if (result && active && !document.hidden) {
              const text = result.getText();
              if (text && text.trim().length > 0) {
                dispatchCandidates([text]);
              }
            }
          });
          fallbackTimerId = window.setInterval(() => {
            if (!active || document.hidden || !videoRef.current || videoRef.current.readyState < 2) return;
            const zxingHit = decodeCenterCropWithZxing(videoRef.current, cropCanvas, zxingReader);
            if (zxingHit) {
              dispatchCandidates([zxingHit]);
            }
          }, 260);
        }
      } catch (err) {
        setError(err instanceof Error ? err.message : 'Camera permission denied');
      }
    }

    start();
    return () => {
      active = false;
      cancelAnimationFrame(rafId);
      if (fallbackTimerId) window.clearInterval(fallbackTimerId);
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
            <div className="space-y-2">
              {cartItems && cartItems.length > 0 && (
                <div className="max-h-28 overflow-y-auto rounded-xl border border-gray-200 bg-gray-50 p-2 space-y-1 text-xs">
                  {[...cartItems].reverse().map((item) => (
                    <div key={item.uuid} className="flex items-center justify-between gap-2">
                      <span className="truncate font-semibold text-gray-800">{item.name}</span>
                      <span className="shrink-0 font-mono-num font-bold text-[#1565C0]">
                        ×{item.quantity} • {item.lineTotal}
                      </span>
                    </div>
                  ))}
                </div>
              )}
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
            </div>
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
