import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { BarChart3, Copy, ExternalLink } from 'lucide-react';
import type { ShortenResponse } from '../types/api';
import { copyToClipboard } from '../utils/clipboard';
import { Button } from './ui/Button';
import { QrCodePanel } from './ui/QrCodePanel';

interface ShortResultCardProps {
  result: ShortenResponse;
}

export function ShortResultCard({ result }: ShortResultCardProps) {
  const [copied, setCopied] = useState(false);
  const copyTimerRef = useRef<number | null>(null);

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
            <ExternalLink size={15} aria-hidden="true" />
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
        </div>
        <div className="meta-text">
          {result.expiresAt
            ? `Expires ${new Date(result.expiresAt).toLocaleDateString()}`
            : 'No expiration'}
        </div>
      </div>

      <QrCodePanel
        code={result.code}
        shortUrl={result.shortUrl}
        expiresAt={result.expiresAt}
        size={128}
        compact
      />
    </section>
  );
}
