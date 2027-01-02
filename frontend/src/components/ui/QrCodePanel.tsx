import { lazy, Suspense, useEffect, useRef, useState } from 'react';
import { Copy, Download, Share2 } from 'lucide-react';
import { copyQrImage, downloadQrPng, downloadQrSvg, shareShortLink } from '../../utils/qrExport';
import { Button } from './Button';

const QrCodeDisplay = lazy(() => import('./QrCodeDisplay'));

interface QrCodePanelProps {
  code: string;
  shortUrl: string;
  expiresAt?: string | null;
  size?: number;
  compact?: boolean;
}

function withQrSource(rawUrl: string): string {
  try {
    const parsed = new URL(rawUrl);
    parsed.searchParams.set('src', 'qr');
    return parsed.toString();
  } catch {
    return rawUrl.includes('?') ? `${rawUrl}&src=qr` : `${rawUrl}?src=qr`;
  }
}

function getThemeToken(name: string, fallback: string): string {
  if (typeof window === 'undefined') return fallback;
  return getComputedStyle(document.documentElement).getPropertyValue(name).trim() || fallback;
}

export function QrCodePanel({
  code,
  shortUrl,
  expiresAt,
  size = 180,
  compact = false,
}: QrCodePanelProps) {
  const qrContainerRef = useRef<HTMLDivElement>(null);
  const statusTimerRef = useRef<number | null>(null);
  const [status, setStatus] = useState<{ kind: 'success' | 'error'; text: string } | null>(null);
  const [busyAction, setBusyAction] = useState<'png' | 'copy' | 'share' | null>(null);

  const qrBg = getThemeToken('--surface', '#FFFFFF');
  const qrFg = getThemeToken('--teal', '#0F5C54');
  const qrEncodedUrl = withQrSource(shortUrl);

  useEffect(() => {
    setStatus(null);
    setBusyAction(null);
  }, [code]);

  useEffect(() => {
    return () => {
      if (statusTimerRef.current !== null) {
        window.clearTimeout(statusTimerRef.current);
      }
    };
  }, []);

  function showStatus(kind: 'success' | 'error', text: string) {
    setStatus({ kind, text });
    if (statusTimerRef.current !== null) {
      window.clearTimeout(statusTimerRef.current);
    }
    statusTimerRef.current = window.setTimeout(() => setStatus(null), 2600);
  }

  function getSvgElement(): SVGSVGElement | null {
    return qrContainerRef.current?.querySelector('svg') ?? null;
  }

  async function handleDownloadPng() {
    const svg = getSvgElement();
    if (!svg || busyAction) return;
    setBusyAction('png');
    try {
      await downloadQrPng(svg, `${code}-qr-1024.png`, 1024, qrBg);
      showStatus('success', 'Downloaded 1024px PNG.');
    } catch (err) {
      showStatus('error', err instanceof Error ? err.message : 'Unable to download PNG.');
    } finally {
      setBusyAction(null);
    }
  }

  function handleDownloadSvg() {
    const svg = getSvgElement();
    if (!svg) return;
    downloadQrSvg(svg, `${code}-qr.svg`);
    showStatus('success', 'Downloaded SVG.');
  }

  async function handleCopyImage() {
    const svg = getSvgElement();
    if (!svg || busyAction) return;
    setBusyAction('copy');
    try {
      const outcome = await copyQrImage(svg, qrBg);
      if (outcome === 'copied') {
        showStatus('success', 'QR image copied.');
      } else {
        showStatus('error', 'Image clipboard copy is not supported in this browser.');
      }
    } catch (err) {
      showStatus('error', err instanceof Error ? err.message : 'Unable to copy QR image.');
    } finally {
      setBusyAction(null);
    }
  }

  async function handleShare() {
    if (busyAction) return;
    setBusyAction('share');
    try {
      const outcome = await shareShortLink(shortUrl, `RapidURL /${code}`);
      if (outcome === 'copied') {
        showStatus('success', 'Short link copied to share.');
      } else if (outcome === 'failed') {
        showStatus('error', 'Unable to share or copy link.');
      }
    } finally {
      setBusyAction(null);
    }
  }

  const expiryText = expiresAt
    ? `This QR code stops working on ${new Date(expiresAt).toLocaleDateString(undefined, {
        month: 'short',
        day: 'numeric',
        year: 'numeric',
      })}.`
    : null;

  return (
    <div className={compact ? 'qr-panel-compact' : 'qr-panel-stack'}>
      <div ref={qrContainerRef} className="qr-box" aria-label="QR Code">
        <Suspense fallback={<div className="skeleton" style={{ width: size, height: size }} />}>
          <QrCodeDisplay value={qrEncodedUrl} size={size} bgColor={qrBg} fgColor={qrFg} />
        </Suspense>
      </div>

      {expiryText && (
        <p className="qr-expiry-warning" role="note">
          {expiryText}
        </p>
      )}

      <div className="qr-actions-grid">
        <Button
          type="button"
          variant="secondary"
          state={busyAction === 'png' ? 'loading' : 'idle'}
          onClick={() => void handleDownloadPng()}
        >
          <Download size={14} aria-hidden="true" />
          <span>PNG (1024px)</span>
        </Button>
        <Button type="button" variant="secondary" onClick={handleDownloadSvg}>
          <Download size={14} aria-hidden="true" />
          <span>SVG</span>
        </Button>
        <Button
          type="button"
          variant="secondary"
          state={busyAction === 'copy' ? 'loading' : 'idle'}
          onClick={() => void handleCopyImage()}
        >
          <Copy size={14} aria-hidden="true" />
          <span>Copy image</span>
        </Button>
        <Button
          type="button"
          variant="primary"
          state={busyAction === 'share' ? 'loading' : 'idle'}
          onClick={() => void handleShare()}
        >
          <Share2 size={14} aria-hidden="true" />
          <span>Share</span>
        </Button>
      </div>

      {status && (
        <p
          className={status.kind === 'error' ? 'field-error' : 'field-warning'}
          role={status.kind === 'error' ? 'alert' : 'status'}
          style={{ margin: 0 }}
        >
          {status.text}
        </p>
      )}
    </div>
  );
}
