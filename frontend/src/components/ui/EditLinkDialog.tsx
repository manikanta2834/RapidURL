import { useEffect, useId, useRef, useState, type FormEvent } from 'react';
import { X } from 'lucide-react';
import { updateShortUrl } from '../../services/urlApi';
import type { ShortenResponse } from '../../types/api';
import { validateHttpUrl } from '../../utils/urlValidation';
import { Button } from './Button';
import { Input } from './Input';

interface EditLinkDialogProps {
  link: ShortenResponse | null;
  onClose: () => void;
  onSaved: (updated: ShortenResponse) => void;
}

const TTL_OPTIONS: { label: string; value: number | null }[] = [
  { label: '1 day', value: 1 },
  { label: '7 days', value: 7 },
  { label: '30 days', value: 30 },
  { label: 'Never', value: null },
];

function inferInitialTtlDays(expiresAt: string | null | undefined): number | null {
  if (!expiresAt) return null;
  const remainingDays = (new Date(expiresAt).getTime() - Date.now()) / 86_400_000;
  if (remainingDays <= 2) return 1;
  if (remainingDays <= 14) return 7;
  return 30;
}

export function EditLinkDialog({ link, onClose, onSaved }: EditLinkDialogProps) {
  const titleId = useId();
  const dialogRef = useRef<HTMLDivElement>(null);
  const previousFocusRef = useRef<HTMLElement | null>(null);
  const onCloseRef = useRef(onClose);
  onCloseRef.current = onClose;

  const [longUrl, setLongUrl] = useState(link?.originalUrl ?? '');
  const [ttlDays, setTtlDays] = useState<number | null>(() => inferInitialTtlDays(link?.expiresAt));
  const [urlError, setUrlError] = useState<string | null>(null);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  const open = link !== null;

  useEffect(() => {
    if (link) {
      setLongUrl(link.originalUrl);
      setTtlDays(inferInitialTtlDays(link.expiresAt));
      setUrlError(null);
      setSubmitError(null);
      setSaving(false);
    }
  }, [link]);

  useEffect(() => {
    if (!open) return;
    previousFocusRef.current = document.activeElement as HTMLElement | null;
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';

    const focusTimer = window.requestAnimationFrame(() => {
      dialogRef.current?.querySelector<HTMLInputElement>('input')?.focus();
    });

    function handleKeyDown(e: KeyboardEvent) {
      if (e.key === 'Escape' && !saving) {
        e.preventDefault();
        onCloseRef.current();
        return;
      }
      if (e.key === 'Tab' && dialogRef.current) {
        const focusable = Array.from(
          dialogRef.current.querySelectorAll<HTMLElement>(
            'button:not(:disabled), [href], input:not(:disabled), [tabindex]:not([tabindex="-1"])'
          )
        );
        if (focusable.length === 0) return;
        const first = focusable[0];
        const last = focusable[focusable.length - 1];
        if (e.shiftKey && document.activeElement === first) {
          e.preventDefault();
          last.focus();
        } else if (!e.shiftKey && document.activeElement === last) {
          e.preventDefault();
          first.focus();
        }
      }
    }

    document.addEventListener('keydown', handleKeyDown);
    return () => {
      window.cancelAnimationFrame(focusTimer);
      document.removeEventListener('keydown', handleKeyDown);
      document.body.style.overflow = prevOverflow;
      previousFocusRef.current?.focus();
    };
  }, [open, saving]);

  if (!link) return null;

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    if (!link || saving) return;

    const err = validateHttpUrl(longUrl);
    if (err) {
      setUrlError(err);
      return;
    }

    setSaving(true);
    setSubmitError(null);
    try {
      const updated = await updateShortUrl(link.code, {
        longUrl: longUrl.trim(),
        ttlDays,
      });
      onSaved(updated);
    } catch (errResponse) {
      setSubmitError(
        errResponse instanceof Error ? errResponse.message : 'Unable to update short link.'
      );
      setSaving(false);
    }
  }

  return (
    <div
      className="modal-backdrop"
      onClick={(e) => {
        if (e.target === e.currentTarget && !saving) {
          onClose();
        }
      }}
    >
      <div
        ref={dialogRef}
        className="card modal-dialog"
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
      >
        <div className="qr-modal-header">
          <div>
            <h2 id={titleId} className="modal-title" style={{ marginBottom: '0.2rem' }}>
              Edit <span className="mono">/{link.code}</span>
            </h2>
            <p className="qr-modal-url mono">{link.shortUrl}</p>
          </div>
          <button
            type="button"
            className="btn-icon"
            aria-label="Close edit dialog"
            onClick={onClose}
            disabled={saving}
          >
            <X size={16} aria-hidden="true" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="stack" style={{ gap: '1rem' }} noValidate>
          <Input
            id="edit-destination-url"
            label="Destination URL"
            type="url"
            placeholder="https://example.com/updated-path"
            value={longUrl}
            error={urlError}
            onChange={(e) => {
              setLongUrl(e.target.value);
              if (urlError) setUrlError(null);
            }}
            onBlur={() => setUrlError(validateHttpUrl(longUrl))}
            disabled={saving}
            required
          />

          <div className="field">
            <span className="field-label">Expiration</span>
            <div className="ttl-group" role="radiogroup" aria-label="Updated expiration">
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
                    disabled={saving}
                  >
                    {opt.label}
                  </button>
                );
              })}
            </div>
            <p className="field-hint">
              Short code stays /{link.code}. Cached redirects are cleared automatically.
            </p>
          </div>

          {submitError && (
            <div className="alert-error" role="alert" style={{ marginTop: 0 }}>
              {submitError}
            </div>
          )}

          <div className="modal-actions">
            <Button type="button" variant="secondary" onClick={onClose} disabled={saving}>
              Cancel
            </Button>
            <Button type="submit" variant="primary" state={saving ? 'loading' : 'idle'}>
              {saving ? 'Saving...' : 'Save changes'}
            </Button>
          </div>
        </form>
      </div>
    </div>
  );
}
