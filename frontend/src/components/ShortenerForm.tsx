import { useEffect, useState, type FormEvent } from 'react';
import { Loader2, Sparkles } from 'lucide-react';
import { RateLimitError, shortenUrl } from '../services/urlApi';
import type { ShortenResponse } from '../types/api';
import { validateHttpUrl } from '../utils/urlValidation';

interface ShortenerFormProps {
  onSuccess: (result: ShortenResponse) => void;
}

const TTL_OPTIONS: { label: string; value: number | null }[] = [
  { label: '1 day', value: 1 },
  { label: '7 days', value: 7 },
  { label: '30 days', value: 30 },
  { label: 'Never expires', value: null },
];

export function ShortenerForm({ onSuccess }: ShortenerFormProps) {
  const [longUrl, setLongUrl] = useState('');
  const [ttlDays, setTtlDays] = useState<number | null>(7);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [cooldownSeconds, setCooldownSeconds] = useState(0);

  useEffect(() => {
    if (cooldownSeconds <= 0) return;
    const timer = window.setInterval(() => {
      setCooldownSeconds((prev) => {
        if (prev <= 1) {
          setError(null);
          return 0;
        }
        return prev - 1;
      });
    }, 1000);
    return () => window.clearInterval(timer);
  }, [cooldownSeconds]);

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    if (cooldownSeconds > 0 || loading) return;

    const validationError = validateHttpUrl(longUrl);
    if (validationError) {
      setError(validationError);
      return;
    }

    setError(null);
    setLoading(true);
    try {
      const created = await shortenUrl({ longUrl: longUrl.trim(), ttlDays });
      onSuccess(created);
      setLongUrl('');
    } catch (err) {
      if (err instanceof RateLimitError) {
        setCooldownSeconds(err.retryAfterSeconds);
        setError(`Too many requests. Retry available in ${err.retryAfterSeconds}s.`);
      } else if (err instanceof Error) {
        setError(err.message);
      } else {
        setError('Unable to shorten URL right now.');
      }
    } finally {
      setLoading(false);
    }
  }

  const isDisabled = loading || cooldownSeconds > 0;

  return (
    <form onSubmit={handleSubmit} className="card" noValidate>
      <h1 className="hero-title">Shorten links at edge speed</h1>
      <p className="hero-subtitle">
        Powered by distributed Base62 IDs, Redis cache-aside, and async click analytics.
      </p>

      <div className="form-row">
        <input
          type="url"
          className="input"
          placeholder="https://example.com/very/long/path"
          aria-label="Long URL"
          value={longUrl}
          onChange={(e) => setLongUrl(e.target.value)}
          disabled={loading}
        />
        <select
          className="select"
          aria-label="Expiration"
          value={ttlDays === null ? 'never' : String(ttlDays)}
          onChange={(e) => setTtlDays(e.target.value === 'never' ? null : Number(e.target.value))}
          disabled={loading}
        >
          {TTL_OPTIONS.map((opt) => (
            <option key={opt.label} value={opt.value === null ? 'never' : String(opt.value)}>
              {opt.label}
            </option>
          ))}
        </select>
        <button type="submit" className="btn-primary" disabled={isDisabled}>
          {loading ? (
            <>
              <Loader2 size={16} className="spin" />
              <span>Shortening...</span>
            </>
          ) : cooldownSeconds > 0 ? (
            <span>Wait {cooldownSeconds}s</span>
          ) : (
            <>
              <Sparkles size={16} />
              <span>Shorten</span>
            </>
          )}
        </button>
      </div>

      {error && (
        <div className="alert-error" role="alert">
          {cooldownSeconds > 0
            ? `Rate limit reached. Please wait ${cooldownSeconds}s before creating another link.`
            : error}
        </div>
      )}
    </form>
  );
}
