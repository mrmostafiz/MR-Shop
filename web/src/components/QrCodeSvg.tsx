import { useMemo } from 'react';
import { BarcodeFormat, EncodeHintType, QRCodeWriter } from '@zxing/library';

interface Props {
  value: string;
  size?: number;
  className?: string;
}

export function QrCodeSvg({ value, size = 76, className = '' }: Props) {
  const matrix = useMemo(() => {
    const clean = value.trim();
    if (!clean) return null;
    try {
      const hints = new Map<EncodeHintType, unknown>();
      hints.set(EncodeHintType.MARGIN, 1);
      const writer = new QRCodeWriter();
      const bits = writer.encode(clean, BarcodeFormat.QR_CODE, 0, 0, hints);
      const w = bits.getWidth();
      const h = bits.getHeight();
      const rects: string[] = [];
      for (let y = 0; y < h; y++) {
        let runStart = -1;
        for (let x = 0; x <= w; x++) {
          const on = x < w && bits.get(x, y);
          if (on && runStart === -1) {
            runStart = x;
          } else if (!on && runStart !== -1) {
            rects.push(`M${runStart},${y}h${x - runStart}v1h-${x - runStart}z`);
            runStart = -1;
          }
        }
      }
      return { width: w, height: h, path: rects.join('') };
    } catch {
      return null;
    }
  }, [value]);

  if (!matrix) return null;

  return (
    <svg
      width={size}
      height={size}
      viewBox={`0 0 ${matrix.width} ${matrix.height}`}
      shapeRendering="crispEdges"
      className={className}
      aria-label="QR Code"
    >
      <rect width={matrix.width} height={matrix.height} fill="#FFFFFF" />
      <path d={matrix.path} fill="#0D2B5C" />
    </svg>
  );
}
