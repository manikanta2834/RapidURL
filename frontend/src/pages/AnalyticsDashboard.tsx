import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  BarChart3,
  Bell,
  Pencil,
  QrCode,
  RefreshCw,
  Search,
  Share2,
  ShieldCheck,
  Sparkles,
  Trash2,
} from 'lucide-react';
import { Button } from '../components/ui/Button';
import { ConfirmDialog } from '../components/ui/ConfirmDialog';
import { EditLinkDialog } from '../components/ui/EditLinkDialog';
import { QrCodePanel } from '../components/ui/QrCodePanel';
import { QrDialog } from '../components/ui/QrDialog';
import { useAuth } from '../context/AuthContext';
import {
  deleteShortUrl,
  getAnalytics,
  getAnalyticsInsights,
  getMyLinks,
  getSystemMetrics,
  saveWebhook,
} from '../services/urlApi';
import type { AnalyticsInsightResponse, AnalyticsResponse, ShortenResponse, SystemMetricsResponse } from '../types/api';
import { copyToClipboard } from '../utils/clipboard';
import { validateHttpUrl } from '../utils/urlValidation';

type StatusFilter = 'all' | 'active' | 'expired';
type SortOption = 'most_clicks' | 'fewest_clicks' | 'newest' | 'oldest';

function isLinkExpired(expiresAt: string | null | undefined): boolean {
  if (!expiresAt) return false;
  return new Date(expiresAt).getTime() <= Date.now();
}

function formatDateLabel(iso: string | null | undefined): string {
  if (!iso) return '—';
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '—';
  return d.toLocaleDateString(undefined, { month: 'short', day: 'numeric', year: 'numeric' });
}

interface AnalyticsDashboardProps {
  onDeleted: (code: string) => void;
  onUpdated?: (updated: ShortenResponse) => void;
  recentLinks?: ShortenResponse[];
}

export default function AnalyticsDashboard({
  onDeleted,
  onUpdated,
  recentLinks = [],
}: AnalyticsDashboardProps) {
  const { code } = useParams<{ code: string }>();
  const navigate = useNavigate();
  const { user } = useAuth();
  const isAdmin = user?.role === 'ADMIN';

  const [systemMetrics, setSystemMetrics] = useState<SystemMetricsResponse | null>(null);
  const [lookupCode, setLookupCode] = useState(code ?? '');
  const [data, setData] = useState<AnalyticsResponse | null>(null);
  const [loading, setLoading] = useState(Boolean(code));
  const [error, setError] = useState<string | null>(null);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [shareCopied, setShareCopied] = useState(false);
  const [qrDialogOpen, setQrDialogOpen] = useState(false);
  const [overviewLinks, setOverviewLinks] = useState<ShortenResponse[]>([]);
  const [overviewLoading, setOverviewLoading] = useState(!code);
  const [overviewError, setOverviewError] = useState<string | null>(null);
  const [overviewSearch, setOverviewSearch] = useState('');
  const [overviewFilter, setOverviewFilter] = useState<StatusFilter>('all');
  const [overviewSort, setOverviewSort] = useState<SortOption>('newest');
  const [editingLink, setEditingLink] = useState<ShortenResponse | null>(null);
  const [overviewQrLink, setOverviewQrLink] = useState<ShortenResponse | null>(null);
  const [daysFilter, setDaysFilter] = useState<7 | 30>(30);

  const [insight, setInsight] = useState<AnalyticsInsightResponse | null>(null);
  const [loadingInsight, setLoadingInsight] = useState(false);

  const [webhookUrl, setWebhookUrl] = useState('');
  const [thresholdClicks, setThresholdClicks] = useState('100');
  const [webhookStatus, setWebhookStatus] = useState<{ kind: 'success' | 'error'; message: string } | null>(null);
  const [savingWebhook, setSavingWebhook] = useState(false);
  const loadRequestIdRef = useRef(0);
  const shareTimerRef = useRef<number | null>(null);
  const overviewFetchedRef = useRef(false);

  useEffect(() => {
    return () => {
      if (shareTimerRef.current !== null) {
        window.clearTimeout(shareTimerRef.current);
      }
    };
  }, []);

  const load = useCallback(async (targetCode: string, days: 7 | 30 = 30) => {
    const requestId = ++loadRequestIdRef.current;
    setLoading(true);
    setError(null);
    try {
      const res = await getAnalytics(targetCode, days);
      if (requestId === loadRequestIdRef.current) {
        setData(res);
      }
    } catch (err) {
      if (requestId === loadRequestIdRef.current) {
        setData(null);
        setError(err instanceof Error ? err.message : 'Unable to load analytics.');
      }
    } finally {
      if (requestId === loadRequestIdRef.current) {
        setLoading(false);
      }
    }
  }, []);

  const loadSystemMetrics = useCallback(async () => {
    if (!isAdmin) {
      setSystemMetrics(null);
      return;
    }
    try {
      setSystemMetrics(await getSystemMetrics());
    } catch {
      // Ignore if unavailable
    }
  }, [isAdmin]);

  useEffect(() => {
    void loadSystemMetrics();
  }, [loadSystemMetrics]);

  useEffect(() => {
    if (code) {
      setLookupCode(code);
      setConfirmDelete(false);
      setInsight(null);
      setWebhookUrl('');
      setThresholdClicks('100');
      setWebhookStatus(null);
      setQrDialogOpen(false);
      setShareCopied(false);
      void load(code, daysFilter);
    } else {
      loadRequestIdRef.current++;
      setData(null);
      setError(null);
      setLoading(false);
    }
  }, [code, daysFilter, load]);

  function handleLookup(e: FormEvent) {
    e.preventDefault();
    const cleaned = lookupCode
      .trim()
      .replace(/^https?:\/\/[^/]+\//i, '')
      .replace(/^\/+/, '')
      .split(/[?#]/)[0];
    if (cleaned) {
      navigate(`/dashboard/${encodeURIComponent(cleaned)}`);
    }
  }

  async function handleDelete() {
    if (!code || deleting) return;
    setDeleting(true);
    try {
      await deleteShortUrl(code);
      onDeleted(code);
      navigate('/');
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Failed to delete link.');
      setDeleting(false);
    }
  }

  async function handleGenerateInsight() {
    if (!code || loadingInsight) return;
    setLoadingInsight(true);
    try {
      const res = await getAnalyticsInsights(code);
      setInsight(res);
    } catch {
      setError('Unable to generate AI insight right now.');
    } finally {
      setLoadingInsight(false);
    }
  }

  async function handleSaveWebhook(e: FormEvent) {
    e.preventDefault();
    if (!code || savingWebhook) return;
    const trimmedUrl = webhookUrl.trim();
    const urlError = validateHttpUrl(trimmedUrl);
    if (urlError) {
      setWebhookStatus({ kind: 'error', message: urlError });
      return;
    }
    const parsedThreshold = Number(thresholdClicks);
    if (!Number.isInteger(parsedThreshold) || parsedThreshold < 1) {
      setWebhookStatus({ kind: 'error', message: 'Click threshold must be a whole number of at least 1.' });
      return;
    }
    setWebhookStatus(null);
    setSavingWebhook(true);
    try {
      const saved = await saveWebhook(code, trimmedUrl, parsedThreshold);
      setWebhookStatus({
        kind: 'success',
        message: `Alert armed for >= ${saved.thresholdClicks} clicks.`,
      });
    } catch (err) {
      setWebhookStatus({
        kind: 'error',
        message: err instanceof Error ? err.message : 'Failed to save webhook.',
      });
    } finally {
      setSavingWebhook(false);
    }
  }

  const chronologicalDaily = useMemo(() => {
    const list = data?.dailyClicks ?? [];
    return [...list].sort((a, b) => a.date.localeCompare(b.date));
  }, [data]);

  const maxDailyClicks = useMemo(() => {
    return chronologicalDaily.reduce((max, d) => Math.max(max, d.clicks), 1);
  }, [chronologicalDaily]);

  const peakDay = useMemo(() => {
    const list = data?.dailyClicks ?? [];
    if (list.length === 0) return null;
    return list.reduce((best, cur) => (cur.clicks > best.clicks ? cur : best));
  }, [data]);

  const avgDailyClicks = useMemo(() => {
    const list = data?.dailyClicks ?? [];
    if (!data || list.length === 0) return '—';
    return (data.totalClicks / list.length).toFixed(1);
  }, [data]);

  const matchedLink = useMemo(
    () =>
      code
        ? overviewLinks.find((item) => item.code === code) ??
          recentLinks.find((item) => item.code === code)
        : undefined,
    [code, overviewLinks, recentLinks]
  );
  const activeShortUrl = matchedLink?.shortUrl ?? (code ? `${window.location.origin}/${code}` : '');

  const loadOverview = useCallback(async () => {
    setOverviewLoading(true);
    setOverviewError(null);
    try {
      const res = await getMyLinks(0, 50);
      setOverviewLinks(Array.isArray(res?.items) ? res.items : []);
    } catch (err) {
      setOverviewError(err instanceof Error ? err.message : 'Unable to load your links.');
    } finally {
      setOverviewLoading(false);
    }
  }, []);

  useEffect(() => {
    if (!code) {
      overviewFetchedRef.current = true;
      void loadOverview();
    } else if (
      user &&
      !overviewFetchedRef.current &&
      overviewLinks.length === 0 &&
      !recentLinks.some((item) => item.code === code)
    ) {
      overviewFetchedRef.current = true;
      void getMyLinks(0, 50)
        .then((res) => {
          if (Array.isArray(res?.items)) {
            setOverviewLinks(res.items);
          }
        })
        .catch(() => {
          // Non-blocking fallback when navigating directly to /dashboard/:code
        });
    }
  }, [code, loadOverview, overviewLinks.length, recentLinks, user]);

  const combinedOverviewLinks = useMemo(() => {
    if (overviewLinks.length === 0) return recentLinks;
    const seen = new Set(overviewLinks.map((l) => l.code));
    return [...overviewLinks, ...recentLinks.filter((l) => !seen.has(l.code))];
  }, [overviewLinks, recentLinks]);

  const overviewStats = useMemo(() => {
    let totalClicks = 0;
    let activeCount = 0;
    let expiredCount = 0;
    for (const item of combinedOverviewLinks) {
      totalClicks += item.totalClicks ?? 0;
      if (isLinkExpired(item.expiresAt)) {
        expiredCount++;
      } else {
        activeCount++;
      }
    }
    return {
      totalLinks: combinedOverviewLinks.length,
      totalClicks,
      activeCount,
      expiredCount,
    };
  }, [combinedOverviewLinks]);

  const topLinks = useMemo(() => {
    return [...combinedOverviewLinks]
      .sort((a, b) => (b.totalClicks ?? 0) - (a.totalClicks ?? 0))
      .slice(0, 3);
  }, [combinedOverviewLinks]);

  const filteredOverviewLinks = useMemo(() => {
    const q = overviewSearch.trim().toLowerCase();
    return combinedOverviewLinks
      .filter((item) => {
        if (overviewFilter === 'active' && isLinkExpired(item.expiresAt)) return false;
        if (overviewFilter === 'expired' && !isLinkExpired(item.expiresAt)) return false;
        if (!q) return true;
        return (
          item.code.toLowerCase().includes(q) ||
          item.originalUrl.toLowerCase().includes(q) ||
          (item.category?.toLowerCase().includes(q) ?? false)
        );
      })
      .sort((a, b) => {
        if (overviewSort === 'most_clicks') {
          return (b.totalClicks ?? 0) - (a.totalClicks ?? 0);
        }
        if (overviewSort === 'fewest_clicks') {
          return (a.totalClicks ?? 0) - (b.totalClicks ?? 0);
        }
        const tA = new Date(a.createdAt).getTime();
        const tB = new Date(b.createdAt).getTime();
        return overviewSort === 'oldest' ? tA - tB : tB - tA;
      });
  }, [combinedOverviewLinks, overviewSearch, overviewFilter, overviewSort]);

  function handleLinkSaved(updated: ShortenResponse) {
    setEditingLink(null);
    setOverviewLinks((prev) =>
      prev.some((item) => item.code === updated.code)
        ? prev.map((item) => (item.code === updated.code ? updated : item))
        : [updated, ...prev]
    );
    onUpdated?.(updated);
  }

  if (!code) {
    return (
      <div className="stack">
        <div className="card">
          <div className="dash-header">
            <div>
              <h1 style={{ margin: 0, fontSize: '1.35rem' }}>Analytics overview</h1>
              <p className="hero-subtitle" style={{ margin: '0.35rem 0 0' }}>
                Manage your links, edit destinations, and inspect click performance.
              </p>
            </div>
            <Link to="/" className="btn-secondary">
              <ArrowLeft size={15} aria-hidden="true" />
              <span>Back</span>
            </Link>
          </div>

          <form onSubmit={handleLookup} className="form-row" style={{ marginTop: '1.1rem' }}>
            <div className="input-wrap">
              <span className="input-prefix mono">/</span>
              <input
                type="text"
                className="input input-with-prefix mono"
                placeholder="Jump to short code (e.g. 6LAze)"
                aria-label="Short code"
                value={lookupCode}
                onChange={(e) => setLookupCode(e.target.value)}
              />
            </div>
            <Button type="submit" variant="primary">
              <Search size={15} aria-hidden="true" />
              <span>View analytics</span>
            </Button>
          </form>

          {overviewError && (
            <div className="alert-error" role="alert" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.75rem', flexWrap: 'wrap' }}>
              <span>{overviewError}</span>
              <Button type="button" variant="secondary" onClick={() => void loadOverview()}>
                <RefreshCw size={14} aria-hidden="true" />
                <span>Retry</span>
              </Button>
            </div>
          )}
        </div>

        {overviewLoading && combinedOverviewLinks.length === 0 ? (
          <div className="stack" aria-busy="true">
            <div className="kpi-grid">
              <div className="card skeleton" style={{ height: 84 }} />
              <div className="card skeleton" style={{ height: 84 }} />
              <div className="card skeleton" style={{ height: 84 }} />
              <div className="card skeleton" style={{ height: 84 }} />
            </div>
            <div className="card skeleton" style={{ height: 180 }} />
          </div>
        ) : (
          <>
            <div className="kpi-grid" aria-label="Links overview summary">
              <div className="card kpi-card">
                <span className="kpi-label">Total Links</span>
                <strong className="kpi-value">{overviewStats.totalLinks}</strong>
              </div>
              <div className="card kpi-card">
                <span className="kpi-label">Total Clicks</span>
                <strong className="kpi-value">{overviewStats.totalClicks}</strong>
              </div>
              <div className="card kpi-card">
                <span className="kpi-label">Active Links</span>
                <strong className="kpi-value">{overviewStats.activeCount}</strong>
              </div>
              <div className="card kpi-card">
                <span className="kpi-label">Expired Links</span>
                <strong className="kpi-value">{overviewStats.expiredCount}</strong>
              </div>
            </div>

            {topLinks.length > 0 && (
              <section className="card" aria-label="Top links">
                <h2 className="section-title">Top links</h2>
                <div className="chip-row" style={{ marginTop: 0 }}>
                  {topLinks.map((item) => (
                    <Link
                      key={item.code}
                      to={`/dashboard/${encodeURIComponent(item.code)}`}
                      className="chip mono"
                    >
                      /{item.code} · {item.totalClicks ?? 0} clicks
                    </Link>
                  ))}
                </div>
              </section>
            )}

            <section className="card" aria-label="Manage links">
              <div className="recent-header" style={{ marginBottom: 0 }}>
                <h2 className="section-title" style={{ margin: 0 }}>
                  Manage links
                </h2>
                <Button type="button" variant="ghost" onClick={() => void loadOverview()} disabled={overviewLoading}>
                  <RefreshCw size={14} className={overviewLoading ? 'spin' : ''} aria-hidden="true" />
                  <span>Refresh</span>
                </Button>
              </div>

              <div className="overview-toolbar">
                <input
                  type="search"
                  className="input overview-search"
                  placeholder="Search by code, destination, or category..."
                  aria-label="Search links"
                  value={overviewSearch}
                  onChange={(e) => setOverviewSearch(e.target.value)}
                />
                <div className="ttl-group" role="radiogroup" aria-label="Filter by status">
                  {(['all', 'active', 'expired'] as StatusFilter[]).map((status) => (
                    <button
                      key={status}
                      type="button"
                      role="radio"
                      aria-checked={overviewFilter === status}
                      className={`ttl-pill ${overviewFilter === status ? 'ttl-pill-active' : ''}`}
                      onClick={() => setOverviewFilter(status)}
                    >
                      {status === 'all' ? 'All' : status === 'active' ? 'Active' : 'Expired'}
                    </button>
                  ))}
                </div>
                <select
                  className="select overview-sort"
                  aria-label="Sort links"
                  value={overviewSort}
                  onChange={(e) => setOverviewSort(e.target.value as SortOption)}
                >
                  <option value="newest">Newest first</option>
                  <option value="oldest">Oldest first</option>
                  <option value="most_clicks">Most clicks</option>
                  <option value="fewest_clicks">Fewest clicks</option>
                </select>
              </div>

              {combinedOverviewLinks.length === 0 ? (
                <p style={{ margin: '1rem 0 0', color: 'var(--muted)' }}>
                  No links yet. Create your first short link on the Shortener page.
                </p>
              ) : filteredOverviewLinks.length === 0 ? (
                <p style={{ margin: '1rem 0 0', color: 'var(--muted)' }}>
                  No links match your current search or filter.
                </p>
              ) : (
                <ul className="recent-list" style={{ marginTop: '1rem' }}>
                  {filteredOverviewLinks.map((item) => {
                    const expired = isLinkExpired(item.expiresAt);
                    return (
                      <li key={item.code} className="recent-item">
                        <div className="recent-urls">
                          <div className="recent-top">
                            <Link to={`/dashboard/${encodeURIComponent(item.code)}`} className="recent-short mono">
                              {item.shortUrl}
                            </Link>
                            <span className={`badge ${expired ? 'badge-expired' : 'badge-success'}`}>
                              {expired ? 'Expired' : 'Active'}
                            </span>
                            {item.category && <span className="badge badge-accent">{item.category}</span>}
                          </div>
                          <span className="recent-long" title={item.originalUrl}>
                            {item.originalUrl}
                          </span>
                          <div className="recent-meta-row tabular">
                            <span>{item.totalClicks ?? 0} {(item.totalClicks ?? 0) === 1 ? 'click' : 'clicks'}</span>
                            <span aria-hidden="true">·</span>
                            <span>Created {formatDateLabel(item.createdAt)}</span>
                            <span aria-hidden="true">·</span>
                            <span>{item.expiresAt ? `Expires ${formatDateLabel(item.expiresAt)}` : 'No expiration'}</span>
                          </div>
                        </div>
                        <div className="recent-actions">
                          <button
                            type="button"
                            className="btn-icon"
                            aria-label={`Edit ${item.code}`}
                            title="Edit link"
                            onClick={() => setEditingLink(item)}
                          >
                            <Pencil size={14} aria-hidden="true" />
                          </button>
                          <button
                            type="button"
                            className="btn-icon"
                            aria-label={`QR code for ${item.code}`}
                            title="QR code"
                            onClick={() => setOverviewQrLink(item)}
                          >
                            <QrCode size={14} aria-hidden="true" />
                          </button>
                          <Link
                            to={`/dashboard/${encodeURIComponent(item.code)}`}
                            className="btn-icon"
                            aria-label={`Analytics for ${item.code}`}
                            title="View analytics"
                          >
                            <BarChart3 size={14} aria-hidden="true" />
                          </Link>
                        </div>
                      </li>
                    );
                  })}
                </ul>
              )}
            </section>
          </>
        )}

        {isAdmin && systemMetrics && (
          <div className="card" aria-label="Admin System Health">
            <div className="recent-header" style={{ marginBottom: '0.75rem' }}>
              <h2 className="section-title" style={{ margin: 0, display: 'inline-flex', alignItems: 'center', gap: '0.45rem' }}>
                <ShieldCheck size={16} color="var(--teal)" aria-hidden="true" />
                <span>Admin system health</span>
              </h2>
              <div style={{ display: 'flex', gap: '0.45rem', alignItems: 'center', flexWrap: 'wrap' }}>
                <span className={`badge ${systemMetrics.postgresStatus === 'UP' ? 'badge-success' : ''}`}>
                  PostgreSQL: {systemMetrics.postgresStatus}
                </span>
                <span className={`badge ${systemMetrics.redisStatus === 'UP' ? 'badge-success' : ''}`}>
                  Redis: {systemMetrics.redisStatus}
                </span>
                <Button
                  type="button"
                  variant="ghost"
                  onClick={() => void loadSystemMetrics()}
                >
                  <RefreshCw size={13} aria-hidden="true" />
                  <span>Refresh</span>
                </Button>
              </div>
            </div>
            <div className="kpi-grid">
              <div className="feature-tile">
                <span className="kpi-label">Cache Hit Ratio</span>
                <strong className="kpi-value" style={{ display: 'block' }}>{systemMetrics.cacheHitRatioPercent}%</strong>
              </div>
              <div className="feature-tile">
                <span className="kpi-label">URLs Created</span>
                <strong className="kpi-value" style={{ display: 'block' }}>{systemMetrics.urlsCreated}</strong>
              </div>
              <div className="feature-tile">
                <span className="kpi-label">Total Redirects</span>
                <strong className="kpi-value" style={{ display: 'block' }}>{systemMetrics.redirects}</strong>
              </div>
              <div className="feature-tile">
                <span className="kpi-label">429 Rate Limited</span>
                <strong className="kpi-value" style={{ display: 'block' }}>{systemMetrics.rateLimitRejected}</strong>
              </div>
            </div>
          </div>
        )}

        <EditLinkDialog
          link={editingLink}
          onClose={() => setEditingLink(null)}
          onSaved={handleLinkSaved}
        />

        <QrDialog
          open={overviewQrLink !== null}
          code={overviewQrLink?.code ?? ''}
          shortUrl={overviewQrLink?.shortUrl ?? ''}
          expiresAt={overviewQrLink?.expiresAt}
          onClose={() => setOverviewQrLink(null)}
        />
      </div>
    );
  }

  return (
    <div className="stack">
      <div className="card">
        <div className="dash-header">
          <div>
            <Link to="/dashboard" className="btn-ghost" style={{ paddingLeft: 0, marginBottom: '0.35rem' }}>
              <ArrowLeft size={14} aria-hidden="true" />
              <span>All analytics</span>
            </Link>
            <h1 style={{ margin: 0, fontSize: '1.4rem' }}>
              Analytics: <span className="mono" style={{ color: 'var(--teal)' }}>/{code}</span>
            </h1>
          </div>
          <div className="result-actions">
            <div className="ttl-group" role="radiogroup" aria-label="Date range">
              {([7, 30] as const).map((d) => (
                <button
                  key={d}
                  type="button"
                  role="radio"
                  aria-checked={daysFilter === d}
                  className={`ttl-pill ${daysFilter === d ? 'ttl-pill-active' : ''}`}
                  onClick={() => setDaysFilter(d)}
                  disabled={loading}
                >
                  {d} days
                </button>
              ))}
            </div>
            {data && matchedLink && (
              <Button
                type="button"
                variant="secondary"
                onClick={() => setEditingLink(matchedLink)}
              >
                <Pencil size={14} aria-hidden="true" />
                <span>Edit link</span>
              </Button>
            )}
            {data && (
              <Button
                type="button"
                variant="secondary"
                state={loadingInsight ? 'loading' : 'idle'}
                onClick={() => void handleGenerateInsight()}
                disabled={loadingInsight}
              >
                {!loadingInsight && <Sparkles size={14} aria-hidden="true" />}
                <span>{loadingInsight ? 'Analyzing...' : 'AI insights'}</span>
              </Button>
            )}
            <Button
              type="button"
              variant="secondary"
              state={loading ? 'loading' : 'idle'}
              onClick={() => void load(code, daysFilter)}
              disabled={loading}
            >
              {!loading && <RefreshCw size={14} aria-hidden="true" />}
              <span>Refresh</span>
            </Button>
            {data && (
              <Button
                type="button"
                variant="danger-outline"
                onClick={() => setConfirmDelete(true)}
                disabled={deleting}
              >
                <Trash2 size={14} aria-hidden="true" />
                <span>Delete link</span>
              </Button>
            )}
          </div>
        </div>

        <ConfirmDialog
          open={confirmDelete}
          title={`Delete /${code}?`}
          description={`This permanently deletes /${code} and stops all redirects. Click analytics for this link will also be removed. This action cannot be undone.`}
          confirmLabel={deleting ? 'Deleting...' : 'Confirm delete'}
          danger
          busy={deleting}
          onCancel={() => setConfirmDelete(false)}
          onConfirm={() => void handleDelete()}
        />

        {error && (
          <div className="alert-error" role="alert" style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '0.75rem', flexWrap: 'wrap' }}>
            <span>{error}</span>
            <Button type="button" variant="secondary" onClick={() => void load(code, daysFilter)}>
              <RefreshCw size={14} aria-hidden="true" />
              <span>Retry</span>
            </Button>
          </div>
        )}
      </div>

      {loading && !data && (
        <div className="stack" aria-busy="true">
          <div className="kpi-grid">
            <div className="card skeleton" style={{ height: 84 }} />
            <div className="card skeleton" style={{ height: 84 }} />
            <div className="card skeleton" style={{ height: 84 }} />
            <div className="card skeleton" style={{ height: 84 }} />
          </div>
          <div className="card skeleton" style={{ height: 210 }} />
        </div>
      )}

      {insight && (
        <section className="card card-ai" aria-label="AI Traffic Summary">
          <div className="recent-header" style={{ marginBottom: '0.55rem' }}>
            <h2 className="section-title" style={{ margin: 0, display: 'inline-flex', alignItems: 'center', gap: '0.45rem' }}>
              <Sparkles size={15} color="var(--teal)" aria-hidden="true" />
              <span>AI traffic summary</span>
            </h2>
            <span className="badge badge-accent">{insight.aiGenerated ? 'Gemini AI' : 'Smart Summary'}</span>
          </div>
          <p style={{ margin: 0, color: 'var(--text)', lineHeight: 1.55 }}>{insight.summary}</p>
        </section>
      )}

      {data && (
        <>
          <div className="kpi-grid">
            <div className="card kpi-card">
              <span className="kpi-label">Total Clicks</span>
              <strong className="kpi-value">{data.totalClicks}</strong>
            </div>
            <div className="card kpi-card">
              <span className="kpi-label">QR Scans</span>
              <strong className="kpi-value">{data.qrScans ?? 0}</strong>
            </div>
            <div className="card kpi-card">
              <span className="kpi-label">Peak Day</span>
              <strong className="kpi-value">
                {peakDay ? `${peakDay.clicks} (${peakDay.date})` : '—'}
              </strong>
            </div>
            <div className="card kpi-card">
              <span className="kpi-label">Active Days</span>
              <strong className="kpi-value">{(data.dailyClicks ?? []).length}</strong>
            </div>
            <div className="card kpi-card">
              <span className="kpi-label">Avg / Active Day</span>
              <strong className="kpi-value">{avgDailyClicks}</strong>
            </div>
          </div>

          <div className="breakdown-grid" aria-label="Traffic breakdowns">
            {[
              { title: 'Referrers', items: data.byReferrer ?? [], empty: 'No referrer data in this window.' },
              { title: 'Devices', items: data.byDevice ?? [], empty: 'No device data in this window.' },
              { title: 'Countries', items: data.byCountry ?? [], empty: 'No country data in this window.' },
            ].map((group) => {
              const groupTotal = group.items.reduce((sum, item) => sum + item.clicks, 0) || 1;
              return (
                <section key={group.title} className="card">
                  <h2 className="section-title">{group.title}</h2>
                  {group.items.length === 0 ? (
                    <p style={{ color: 'var(--muted)', margin: 0, fontSize: '0.86rem' }}>
                      {group.empty}
                    </p>
                  ) : (
                    <ul className="breakdown-list">
                      {group.items.map((item) => {
                        const pct = Math.round((item.clicks / groupTotal) * 100);
                        return (
                          <li key={item.label} className="breakdown-row">
                            <div className="breakdown-meta">
                              <span className="breakdown-label" title={item.label}>
                                {item.label}
                              </span>
                              <span className="tabular breakdown-count">
                                {item.clicks} ({pct}%)
                              </span>
                            </div>
                            <div className="breakdown-track">
                              <div className="breakdown-fill" style={{ width: `${pct}%` }} />
                            </div>
                          </li>
                        );
                      })}
                    </ul>
                  )}
                </section>
              );
            })}
          </div>

          <section className="card">
            <h2 className="section-title">Daily Clicks</h2>
            {chronologicalDaily.length === 0 ? (
              <div className="empty-analytics">
                <p style={{ color: 'var(--muted)', margin: 0 }}>
                  No clicks yet. Share your link or QR code
                </p>
                <div className="empty-analytics-actions">
                  <Button
                    type="button"
                    variant="primary"
                    state={shareCopied ? 'success' : 'idle'}
                    onClick={async () => {
                      const shortUrl = `${window.location.origin}/${code}`;
                      if (typeof navigator !== 'undefined' && typeof navigator.share === 'function') {
                        try {
                          await navigator.share({ title: `RapidURL /${code}`, url: shortUrl });
                          return;
                        } catch {
                          // Fallback to clipboard copy
                        }
                      }
                      const ok = await copyToClipboard(shortUrl);
                      if (ok) {
                        setShareCopied(true);
                        if (shareTimerRef.current !== null) {
                          window.clearTimeout(shareTimerRef.current);
                        }
                        shareTimerRef.current = window.setTimeout(() => setShareCopied(false), 2000);
                      }
                    }}
                  >
                    {!shareCopied && <Share2 size={14} aria-hidden="true" />}
                    <span>{shareCopied ? 'Link copied!' : 'Share link'}</span>
                  </Button>
                  <Button
                    type="button"
                    variant="secondary"
                    onClick={() => setQrDialogOpen(true)}
                  >
                    <QrCode size={14} aria-hidden="true" />
                    <span>QR code</span>
                  </Button>
                </div>
              </div>
            ) : (
              <div className="bar-chart" role="img" aria-label="Daily clicks bar chart">
                {chronologicalDaily.map((item) => {
                  const pct = Math.max(8, Math.round((item.clicks / maxDailyClicks) * 100));
                  const isPeak = peakDay?.date === item.date && item.clicks > 0;
                  return (
                    <div key={item.date} className="bar-col" title={`${item.date}: ${item.clicks} clicks`}>
                      <span className="bar-count">{item.clicks}</span>
                      <div className="bar-track">
                        <div
                          className={`bar-fill ${isPeak ? 'bar-fill-peak' : ''}`}
                          style={{ height: `${pct}%` }}
                        />
                      </div>
                      <span className="bar-label">{item.date.slice(5)}</span>
                    </div>
                  );
                })}
              </div>
            )}
          </section>

          <section className="card">
            <h2 className="section-title">Recent Activity</h2>
            {(data.recentActivity ?? []).length === 0 ? (
              <p style={{ color: 'var(--muted)', margin: 0 }}>No recent click events.</p>
            ) : (
              <div className="table-wrap">
                <table className="activity-table">
                  <thead>
                    <tr>
                      <th>Time</th>
                      <th>Referrer</th>
                      <th>User Agent</th>
                    </tr>
                  </thead>
                  <tbody>
                    {(data.recentActivity ?? []).map((ev) => (
                      <tr key={ev.eventId}>
                        <td className="tabular">{new Date(ev.timestamp).toLocaleString()}</td>
                        <td>
                          {ev.referrer ? (
                            ev.referrer
                          ) : (
                            <span className="badge">Direct</span>
                          )}
                        </td>
                        <td className="ua-cell" title={ev.userAgent}>
                          {ev.userAgent || 'Unknown'}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>

          <section className="card">
            <h2 className="section-title">QR Code</h2>
            <QrCodePanel
              code={code}
              shortUrl={activeShortUrl}
              expiresAt={matchedLink?.expiresAt}
              size={168}
            />
          </section>

          <section className="card">
            <h2 className="section-title">Viral spike webhook alert</h2>
            <form onSubmit={handleSaveWebhook} className="form-row" noValidate>
              <div className="input-wrap">
                <input
                  type="url"
                  className="input"
                  placeholder="https://hooks.example.com/rapidurl"
                  aria-label="Webhook URL"
                  value={webhookUrl}
                  onChange={(e) => setWebhookUrl(e.target.value)}
                  disabled={savingWebhook}
                />
              </div>
              <input
                type="number"
                min={1}
                className="input tabular webhook-threshold-input"
                aria-label="Click Threshold"
                value={thresholdClicks}
                onChange={(e) => setThresholdClicks(e.target.value)}
                disabled={savingWebhook}
              />
              <Button type="submit" variant="secondary" state={savingWebhook ? 'loading' : 'idle'}>
                {!savingWebhook && <Bell size={14} aria-hidden="true" />}
                <span>{savingWebhook ? 'Saving...' : 'Save alert'}</span>
              </Button>
            </form>
            {webhookStatus && (
              <p
                className={webhookStatus.kind === 'error' ? 'field-error' : 'field-warning'}
                style={{ marginTop: '0.65rem' }}
                role={webhookStatus.kind === 'error' ? 'alert' : 'status'}
              >
                {webhookStatus.message}
              </p>
            )}
          </section>
        </>
      )}

      <QrDialog
        open={qrDialogOpen}
        code={code}
        shortUrl={activeShortUrl}
        expiresAt={matchedLink?.expiresAt}
        onClose={() => setQrDialogOpen(false)}
      />

      <EditLinkDialog
        link={editingLink}
        onClose={() => setEditingLink(null)}
        onSaved={handleLinkSaved}
      />
    </div>
  );
}
