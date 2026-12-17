import { useState } from 'react';
import { Link } from 'react-router-dom';
import { BarChart3, Check, Copy, Trash2 } from 'lucide-react';
import type { ShortenResponse } from '../types/api';
import { copyToClipboard } from '../utils/clipboard';

interface RecentLinksListProps {
  links: ShortenResponse[];
  onClear: () => void;
}

export function RecentLinksList({ links, onClear }: RecentLinksListProps) {
  const [copiedCode, setCopiedCode] = useState<string | null>(null);

  if (links.length === 0) {
    return null;
  }

  async function copyItem(item: ShortenResponse) {
    const ok = await copyToClipboard(item.shortUrl);
    if (ok) {
      setCopiedCode(item.code);
      window.setTimeout(() => setCopiedCode(null), 1500);
    }
  }

  return (
    <section className="card recent-card">
      <div className="recent-header">
        <h2 style={{ margin: 0, fontSize: '1rem' }}>Recent Links</h2>
        <button type="button" className="btn-ghost" onClick={onClear}>
          <Trash2 size={14} />
          <span>Clear</span>
        </button>
      </div>
      <ul className="recent-list">
        {links.map((item) => (
          <li key={item.code} className="recent-item">
            <div className="recent-urls">
              <a href={item.shortUrl} target="_blank" rel="noreferrer" className="recent-short">
                {item.shortUrl}
              </a>
              <span className="recent-long" title={item.originalUrl}>
                {item.originalUrl}
              </span>
            </div>
            <div className="recent-actions">
              <button
                type="button"
                className="btn-icon"
                aria-label={`Copy ${item.code}`}
                onClick={() => copyItem(item)}
              >
                {copiedCode === item.code ? <Check size={14} color="var(--success)" /> : <Copy size={14} />}
              </button>
              <Link
                to={`/dashboard/${item.code}`}
                className="btn-icon"
                aria-label={`Analytics for ${item.code}`}
              >
                <BarChart3 size={14} />
              </Link>
            </div>
          </li>
        ))}
      </ul>
    </section>
  );
}
