import { lazy, Suspense, useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { BarChart3, Check, Copy, ExternalLink, QrCode, Trash2 } from 'lucide-react';
import type { ShortenResponse } from '../types/api';
import { copyToClipboard } from '../utils/clipboard';
import { ConfirmDialog } from './ui/ConfirmDialog';

const QrDialog = lazy(() => import('./ui/QrDialog'));

function formatShortDate(iso: string | null | undefined): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '—';
  return d.toLocaleDateString(undefined, { month: 'short', day: 'numeric', year: 'numeric' });
}

interface RecentLinksListProps {
  links: ShortenResponse[];
  onClear: () => void;
}

export function RecentLinksList({ links, onClear }: RecentLinksListProps) {
  const [copiedCode, setCopiedCode] = useState<string | null>(null);
  const [filter, setFilter] = useState('');
  const [confirmClearOpen, setConfirmClearOpen] = useState(false);
  const [qrItem, setQrItem] = useState<ShortenResponse | null>(null);
  const copyTimerRef = useRef<number | null>(null);

  useEffect(() => {
    return () => {
      if (copyTimerRef.current !== null) {
        window.clearTimeout(copyTimerRef.current);
      }
    };
  }, []);

  const filteredLinks = useMemo(() => {
    const q = filter.trim().toLowerCase();
    if (!q) return links;
    return links.filter(
      (item) =>
        item.code.toLowerCase().includes(q) ||
        item.originalUrl.toLowerCase().includes(q) ||
        (item.category?.toLowerCase().includes(q) ?? false)
    );
  }, [links, filter]);

  if (links.length === 0) {
    return (
      <section className="feature-grid" aria-label="Platform highlights">
        <div className="feature-tile">
          <div className="feature-title">
            <span>Redis Cache-Aside</span>
          </div>
          <p className="feature-desc">
            Sub-millisecond edge redirects with bounded TTLs and PostgreSQL fallback.
          </p>
        </div>
        <div className="feature-tile">
          <div className="feature-title">
            <span>AI Safety &amp; Rate Limits</span>
          </div>
          <p className="feature-desc">
            Gemini phishing guard, smart alias suggestions, and sliding-window rate protection.
          </p>
        </div>
        <div className="feature-tile">
          <div className="feature-title">
            <span>Async Click Analytics</span>
          </div>
          <p className="feature-desc">
            Non-blocking Redis Streams telemetry with daily charts, QR exports, and spike alerts.
          </p>
        </div>
      </section>
    );
  }

  async function copyItem(item: ShortenResponse) {
    const ok = await copyToClipboard(item.shortUrl);
    if (ok) {
      setCopiedCode(item.code);
      if (copyTimerRef.current !== null) {
        window.clearTimeout(copyTimerRef.current);
      }
      copyTimerRef.current = window.setTimeout(() => setCopiedCode(null), 1500);
    }
  }

  return (
    <section className="card recent-card">
      <div className="recent-header">
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
          <h2 style={{ margin: 0, fontSize: '1rem' }}>Recent Links</h2>
          <span className="badge tabular">{links.length}</span>
        </div>
        <div className="recent-tools">
          {links.length >= 3 && (
            <input
              type="search"
              className="input recent-filter"
              placeholder="Filter links..."
              aria-label="Filter recent links"
              value={filter}
              onChange={(e) => setFilter(e.target.value)}
            />
          )}
          <button type="button" className="btn-ghost" onClick={() => setConfirmClearOpen(true)}>
            <Trash2 size={14} aria-hidden="true" />
            <span>Clear</span>
          </button>
        </div>
      </div>

      {filteredLinks.length === 0 ? (
        <p style={{ margin: 0, color: 'var(--muted)', fontSize: '0.86rem' }}>
          No recent links match &ldquo;{filter}&rdquo;.
        </p>
      ) : (
        <ul className="recent-list">
          {filteredLinks.map((item) => (
            <li key={item.code} className="recent-item">
              <div className="recent-urls">
                <div className="recent-top">
                  <a href={item.shortUrl} target="_blank" rel="noreferrer" className="recent-short mono">
                    {item.shortUrl}
                  </a>
                  {item.category && <span className="badge badge-accent">{item.category}</span>}
                </div>
                <span className="recent-long" title={item.originalUrl}>
                  {item.originalUrl}
                </span>
                <div className="recent-meta-row tabular">
                  <span>{item.totalClicks ?? 0} {(item.totalClicks ?? 0) === 1 ? 'click' : 'clicks'}</span>
                  <span aria-hidden="true">·</span>
                  <span>Created {formatShortDate(item.createdAt)}</span>
                  <span aria-hidden="true">·</span>
                  <span>{item.expiresAt ? `Expires ${formatShortDate(item.expiresAt)}` : 'No expiration'}</span>
                </div>
              </div>
              <div className="recent-actions">
                <button
                  type="button"
                  className="btn-icon"
                  aria-label={`Copy ${item.code}`}
                  title="Copy short URL"
                  onClick={() => copyItem(item)}
                >
                  {copiedCode === item.code ? <Check size={14} color="var(--success)" /> : <Copy size={14} />}
                </button>
                <button
                  type="button"
                  className="btn-icon"
                  aria-label={`QR code for ${item.code}`}
                  title="QR code"
                  onClick={() => setQrItem(item)}
                >
                  <QrCode size={14} aria-hidden="true" />
                </button>
                <a
                  href={item.shortUrl}
                  target="_blank"
                  rel="noreferrer"
                  className="btn-icon"
                  aria-label={`Open ${item.code}`}
                  title="Open destination"
                >
                  <ExternalLink size={14} />
                </a>
                <Link
                  to={`/dashboard/${item.code}`}
                  className="btn-icon"
                  aria-label={`Analytics for ${item.code}`}
                  title="View analytics"
                >
                  <BarChart3 size={14} />
                </Link>
              </div>
            </li>
          ))}
        </ul>
      )}

      <ConfirmDialog
        open={confirmClearOpen}
        title="Clear recent links?"
        description={`This removes ${links.length} saved link${links.length === 1 ? '' : 's'} from this browser's recent list. Your shortened links and analytics on the server will not be deleted.`}
        confirmLabel="Clear list"
        danger
        onCancel={() => setConfirmClearOpen(false)}
        onConfirm={() => {
          setConfirmClearOpen(false);
          onClear();
        }}
      />

      {qrItem && (
        <Suspense fallback={null}>
          <QrDialog
            open
            code={qrItem.code}
            shortUrl={qrItem.shortUrl}
            expiresAt={qrItem.expiresAt}
            onClose={() => setQrItem(null)}
          />
        </Suspense>
      )}
    </section>
  );
}
