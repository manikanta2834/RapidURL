import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { BarChart3, Copy, Download, ExternalLink } from 'lucide-react';
import { QRCodeSVG } from 'qrcode.react';
import type { ShortenResponse } from '../types/api';
import { copyToClipboard } from '../utils/clipboard';
import { Button } from './ui/Button';

interface ShortResultCardProps {
  result: ShortenResponse;
}

function getThemeToken(name: string, fallback: string): string {
  if (typeof window === 'undefined') return fallback;
  return getComputedStyle(document.documentElement).getPropertyValue(name).trim() || fallback;
}

export function ShortResultCard({ result }: ShortResultCardProps) {
  const [copied, setCopied] = useState(false);
  const qrContainerRef = useRef<HTMLDivElement>(null);
  const copyTimerRef = useRef<number | null>(null);
  const qrBg = getThemeToken('--surface', '#FFFFFF');
  const qrFg = getThemeToken('--heading', '#14201E');

  useEffect(() => {
    return () => {
      if (copyTimerRef.current !== null) {
        window.clearTimeout(copyTimerRef.current);
      }
    };
  }, []);

  async function handleCopy() {
    const ok = await copyToClipboard(result.shortUrl);
    if (ok) {
      setCopied(true);
      if (copyTimerRef.current !== null) {
        window.clearTimeout(copyTimerRef.current);
      }
      copyTimerRef.current = window.setTimeout(() => setCopied(false), 2000);
    }
  }

  function downloadSvg() {
    const svg = qrContainerRef.current?.querySelector('svg');
    if (!svg) return;
    const serialized = new XMLSerializer().serializeToString(svg);
    const blob = new Blob([serialized], { type: 'image/svg+xml;charset=utf-8' });
    triggerDownload(blob, `${result.code}-qr.svg`);
  }

  function downloadPng() {
    const svg = qrContainerRef.current?.querySelector('svg');
    if (!svg) return;
    const serialized = new XMLSerializer().serializeToString(svg);
    const img = new Image();
    const svgBlob = new Blob([serialized], { type: 'image/svg+xml;charset=utf-8' });
    const url = URL.createObjectURL(svgBlob);
    img.onload = () => {
      const canvas = document.createElement('canvas');
      canvas.width = 256;
      canvas.height = 256;
      const ctx = canvas.getContext('2d');
      if (ctx) {
        ctx.fillStyle = qrBg;
        ctx.fillRect(0, 0, 256, 256);
        ctx.drawImage(img, 0, 0, 256, 256);
        canvas.toBlob((pngBlob) => {
          if (pngBlob) triggerDownload(pngBlob, `${result.code}-qr.png`);
        }, 'image/png');
      }
      URL.revokeObjectURL(url);
    };
    img.onerror = () => URL.revokeObjectURL(url);
    img.src = url;
  }

  function triggerDownload(blob: Blob, filename: string) {
    const href = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = href;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    URL.revokeObjectURL(href);
  }

  return (
    <section className="card card-result result-card" aria-label="Shortened URL result">
      <div className="result-info">
        <div className="chip-row" style={{ marginTop: 0 }}>
          <span className="badge badge-success">Ready to share</span>
          {result.category && <span className="badge badge-accent">{result.category}</span>}
        </div>
        <div className="short-url-row">
          <a href={result.shortUrl} target="_blank" rel="noreferrer" className="short-url-link mono">
            {result.shortUrl}
            <ExternalLink size={15} />
          </a>
        </div>
        <p className="original-url" title={result.originalUrl}>
          {result.originalUrl}
        </p>
        <div className="result-actions">
          <Button
            type="button"
            variant="primary"
            state={copied ? 'success' : 'idle'}
            style={{ padding: '0.52rem 0.95rem' }}
            onClick={handleCopy}
          >
            {!copied && <Copy size={15} aria-hidden="true" />}
            <span>{copied ? 'Copied!' : 'Copy link'}</span>
          </Button>
          <Link to={`/dashboard/${result.code}`} className="btn-secondary">
            <BarChart3 size={15} aria-hidden="true" />
            <span>View analytics</span>
          </Link>
          <Button type="button" variant="secondary" onClick={downloadSvg}>
            <Download size={14} aria-hidden="true" />
            <span>SVG</span>
          </Button>
          <Button type="button" variant="secondary" onClick={downloadPng}>
            <Download size={14} aria-hidden="true" />
            <span>PNG</span>
          </Button>
        </div>
        <div className="meta-text">
          {result.expiresAt
            ? `Expires ${new Date(result.expiresAt).toLocaleDateString()}`
            : 'No expiration'}
        </div>
      </div>

      <div className="qr-panel">
        <div ref={qrContainerRef} className="qr-box" aria-label="QR Code">
          <QRCodeSVG value={result.shortUrl} size={112} bgColor={qrBg} fgColor={qrFg} />
        </div>
        <span className="qr-caption">Scan to open</span>
      </div>
    </section>
  );
}
