import { useState } from 'react';
import { Link } from 'react-router-dom';
import { BarChart3, Check, Copy, ExternalLink } from 'lucide-react';
import { QRCodeSVG } from 'qrcode.react';
import type { ShortenResponse } from '../types/api';
import { copyToClipboard } from '../utils/clipboard';

interface ShortResultCardProps {
  result: ShortenResponse;
}

export function ShortResultCard({ result }: ShortResultCardProps) {
  const [copied, setCopied] = useState(false);

  async function handleCopy() {
    const ok = await copyToClipboard(result.shortUrl);
    if (ok) {
      setCopied(true);
      window.setTimeout(() => setCopied(false), 2000);
    }
  }

  return (
    <section className="card result-card" aria-label="Shortened URL result">
      <div className="result-info">
        <span className="badge">Ready to share</span>
        <div className="short-url-row">
          <a href={result.shortUrl} target="_blank" rel="noreferrer" className="short-url-link">
            {result.shortUrl}
            <ExternalLink size={15} />
          </a>
        </div>
        <p className="original-url" title={result.originalUrl}>
          {result.originalUrl}
        </p>
        <div className="result-actions">
          <button type="button" className="btn-secondary" onClick={handleCopy}>
            {copied ? <Check size={15} color="var(--success)" /> : <Copy size={15} />}
            <span>{copied ? 'Copied!' : 'Copy link'}</span>
          </button>
          <Link to={`/dashboard/${result.code}`} className="btn-secondary">
            <BarChart3 size={15} />
            <span>View Analytics</span>
          </Link>
        </div>
        <div className="meta-text">
          {result.expiresAt
            ? `Expires ${new Date(result.expiresAt).toLocaleDateString()}`
            : 'No expiration'}
        </div>
      </div>

      <div className="qr-box" aria-label="QR Code">
        <QRCodeSVG value={result.shortUrl} size={112} bgColor="#ffffff" fgColor="#0b1020" />
      </div>
    </section>
  );
}
