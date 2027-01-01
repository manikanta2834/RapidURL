import { useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import { CheckCircle2, ClipboardPaste, Sparkles, Wand2, X } from 'lucide-react';
import { RateLimitError, shortenUrl, suggestAliases } from '../services/urlApi';
import type { ShortenResponse } from '../types/api';
import { validateHttpUrl } from '../utils/urlValidation';
import { Button } from './ui/Button';

interface ShortenerFormProps {
  onSuccess: (result: ShortenResponse) => void;
}

const TTL_OPTIONS: { label: string; value: number | null }[] = [
  { label: '1 day', value: 1 },
  { label: '7 days', value: 7 },
  { label: '30 days', value: 30 },
  { label: 'Never', value: null },
];

export function ShortenerForm({ onSuccess }: ShortenerFormProps) {
  const [longUrl, setLongUrl] = useState('');
  const [ttlDays, setTtlDays] = useState<number | null>(7);
  const [customAlias, setCustomAlias] = useState('');
  const [category, setCategory] = useState('');
  const [suggestions, setSuggestions] = useState<string[]>([]);
  const [suggesting, setSuggesting] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [cooldownSeconds, setCooldownSeconds] = useState(0);
  const submittingRef = useRef(false);

  const isUrlValid = useMemo(() => {
    return longUrl.trim().length > 0 && validateHttpUrl(longUrl) === null;
  }, [longUrl]);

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

  async function handlePaste() {
    try {
      const text = await navigator.clipboard?.readText();
      if (text) {
        setLongUrl(text.trim());
        if (cooldownSeconds === 0) setError(null);
      }
    } catch {
      // Clipboard read permission denied or unavailable; ignore silently.
    }
  }

  async function handleSuggestAlias() {
    const validationError = validateHttpUrl(longUrl);
    if (validationError) {
      setError(validationError);
      return;
    }
    setError(null);
    setSuggesting(true);
    try {
      const res = await suggestAliases(longUrl.trim());
      setSuggestions(res.suggestions);
      if (res.category && !category) {
        setCategory(res.category);
      }
      if (res.suggestions.length > 0 && !customAlias) {
        setCustomAlias(res.suggestions[0]);
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Unable to generate alias suggestions right now.');
    } finally {
      setSuggesting(false);
    }
  }

  async function handleSubmit(event: FormEvent) {
    event.preventDefault();
    if (submittingRef.current || cooldownSeconds > 0 || loading) return;

    const validationError = validateHttpUrl(longUrl);
    if (validationError) {
      setError(validationError);
      return;
    }

    submittingRef.current = true;
    setError(null);
    setLoading(true);
    try {
      const created = await shortenUrl({
        longUrl: longUrl.trim(),
        ttlDays,
        customAlias: customAlias.trim() || null,
        category: category.trim() || null,
      });
      onSuccess(created);
      setLongUrl('');
      setCustomAlias('');
      setCategory('');
      setSuggestions([]);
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
      submittingRef.current = false;
      setLoading(false);
    }
  }

  const isDisabled = loading || cooldownSeconds > 0;

  return (
    <form onSubmit={handleSubmit} className="card" noValidate>
      <h1 className="hero-title">Shorten a link</h1>
      <p className="hero-subtitle">
        Long links in, clean links out — with Base62 IDs, Redis edge caching, and async click analytics.
      </p>

      <div className="form-row">
        <div className="input-wrap">
          <input
            type="url"
            className="input input-with-actions"
            placeholder="https://example.com/very/long/path"
            aria-label="Long URL"
            value={longUrl}
            onChange={(e) => {
              setLongUrl(e.target.value);
              if (cooldownSeconds === 0 && error) setError(null);
            }}
            onBlur={() => {
              if (cooldownSeconds === 0 && longUrl.trim().length > 0) {
                setError(validateHttpUrl(longUrl));
              }
            }}
            disabled={loading}
          />
          <div className="input-actions">
            {longUrl ? (
              <button
                type="button"
                className="input-action-btn"
                aria-label="Clear URL"
                onClick={() => {
                  setLongUrl('');
                  if (cooldownSeconds === 0) setError(null);
                }}
              >
                <X size={13} />
              </button>
            ) : (
              <button
                type="button"
                className="input-action-btn"
                aria-label="Paste URL"
                onClick={() => void handlePaste()}
              >
                <ClipboardPaste size={13} />
                <span>Paste</span>
              </button>
            )}
          </div>
        </div>

        <Button
          type="submit"
          variant="primary"
          state={loading ? 'loading' : 'idle'}
          disabled={isDisabled}
        >
          {loading ? (
            'Shortening...'
          ) : cooldownSeconds > 0 ? (
            `Wait ${cooldownSeconds}s`
          ) : (
            <>
              <Sparkles size={16} aria-hidden="true" />
              <span>Shorten</span>
            </>
          )}
        </Button>
      </div>

      <div className="form-meta-bar">
        <div className="ttl-group" role="radiogroup" aria-label="Expiration">
          <span className="ttl-label">Expires</span>
          {TTL_OPTIONS.map((opt) => {
            const active = ttlDays === opt.value;
            return (
              <button
                key={opt.label}
                type="button"
                role="radio"
                aria-checked={active}
                className={`ttl-pill ${active ? 'ttl-pill-active' : ''}`}
                onClick={() => setTtlDays(opt.value)}
                disabled={loading}
              >
                {opt.label}
              </button>
            );
          })}
        </div>

        {isUrlValid && (
          <span className="url-status-pill">
            <CheckCircle2 size={14} />
            <span>Valid HTTP/HTTPS destination</span>
          </span>
        )}
      </div>

      <div className="alias-row">
        <div className="input-wrap alias-wrap">
          <span className="input-prefix mono">/</span>
          <input
            type="text"
            className="input alias-input mono"
            placeholder="Optional custom alias (e.g. gh-rapidurl)"
            aria-label="Custom alias"
            value={customAlias}
            onChange={(e) => setCustomAlias(e.target.value)}
            disabled={loading}
          />
        </div>
        <Button
          type="button"
          variant="secondary"
          state={suggesting ? 'loading' : 'idle'}
          onClick={() => void handleSuggestAlias()}
          disabled={loading || suggesting}
        >
          {!suggesting && <Wand2 size={14} aria-hidden="true" />}
          <span>{suggesting ? 'Suggesting...' : 'Suggest alias'}</span>
        </Button>
        {category && <span className="badge badge-accent">{category}</span>}
      </div>

      {suggestions.length > 0 && (
        <div className="chip-row" aria-label="Alias suggestions">
          {suggestions.map((alias) => (
            <button
              key={alias}
              type="button"
              className={`chip mono ${customAlias === alias ? 'chip-active' : ''}`}
              onClick={() => setCustomAlias(alias)}
            >
              /{alias}
            </button>
          ))}
        </div>
      )}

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
