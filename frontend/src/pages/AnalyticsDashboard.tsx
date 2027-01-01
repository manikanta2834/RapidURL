import { useCallback, useEffect, useMemo, useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, Bell, RefreshCw, Search, ShieldCheck, Sparkles, Trash2 } from 'lucide-react';
import { Button } from '../components/ui/Button';
import { useAuth } from '../context/AuthContext';
import { deleteShortUrl, getAnalytics, getAnalyticsInsights, getSystemMetrics, saveWebhook } from '../services/urlApi';
import type { AnalyticsInsightResponse, AnalyticsResponse, ShortenResponse, SystemMetricsResponse } from '../types/api';
import { validateHttpUrl } from '../utils/urlValidation';

interface AnalyticsDashboardProps {
  onDeleted: (code: string) => void;
  recentLinks?: ShortenResponse[];
}

export default function AnalyticsDashboard({
  onDeleted,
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

  const [insight, setInsight] = useState<AnalyticsInsightResponse | null>(null);
  const [loadingInsight, setLoadingInsight] = useState(false);

  const [webhookUrl, setWebhookUrl] = useState('');
  const [thresholdClicks, setThresholdClicks] = useState('100');
  const [webhookStatus, setWebhookStatus] = useState<{ kind: 'success' | 'error'; message: string } | null>(null);
  const [savingWebhook, setSavingWebhook] = useState(false);
  const loadRequestIdRef = useRef(0);

  const load = useCallback(async (targetCode: string) => {
    const requestId = ++loadRequestIdRef.current;
    setLoading(true);
    setError(null);
    try {
      const res = await getAnalytics(targetCode);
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
      void load(code);
    } else {
      loadRequestIdRef.current++;
      setData(null);
      setError(null);
      setLoading(false);
    }
  }, [code, load]);

  function handleLookup(e: FormEvent) {
    e.preventDefault();
    const trimmed = lookupCode.trim();
    if (trimmed) {
      navigate(`/dashboard/${encodeURIComponent(trimmed)}`);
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
    if (!data) return [];
    return [...data.dailyClicks].sort((a, b) => a.date.localeCompare(b.date));
  }, [data]);

  const maxDailyClicks = useMemo(() => {
    return chronologicalDaily.reduce((max, d) => Math.max(max, d.clicks), 1);
  }, [chronologicalDaily]);

  const peakDay = useMemo(() => {
    if (!data || data.dailyClicks.length === 0) return null;
    return data.dailyClicks.reduce((best, cur) => (cur.clicks > best.clicks ? cur : best));
  }, [data]);

  const avgDailyClicks = useMemo(() => {
    if (!data || data.dailyClicks.length === 0) return '—';
    return (data.totalClicks / data.dailyClicks.length).toFixed(1);
  }, [data]);

  if (!code) {
    return (
      <div className="card">
        <div className="dash-header">
          <div>
            <h1 style={{ margin: 0, fontSize: '1.35rem' }}>Click analytics lookup</h1>
            <p className="hero-subtitle" style={{ margin: '0.35rem 0 0' }}>
              Inspect click trends, AI traffic summaries, and viral spike alerts for any short code.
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
              placeholder="Enter short code (e.g. 6LAze)"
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

        {recentLinks.length > 0 && (
          <div style={{ marginTop: '1.25rem' }}>
            <div className="kpi-label" style={{ marginBottom: '0.5rem' }}>
              Quick-pick from your recent links
            </div>
            <div className="chip-row" style={{ marginTop: 0 }}>
              {recentLinks.slice(0, 8).map((item) => (
                <Link
                  key={item.code}
                  to={`/dashboard/${encodeURIComponent(item.code)}`}
                  className="chip mono"
                >
                  /{item.code}
                </Link>
              ))}
            </div>
          </div>
        )}

        {isAdmin && systemMetrics && (
          <div style={{ marginTop: '1.5rem', paddingTop: '1.25rem', borderTop: '1px solid var(--border)' }} aria-label="Admin System Health">
            <div className="recent-header" style={{ marginBottom: '0.75rem' }}>
              <h2 className="section-title" style={{ margin: 0, display: 'inline-flex', alignItems: 'center', gap: '0.45rem' }}>
                <ShieldCheck size={16} color="var(--mint)" aria-hidden="true" />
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
      </div>
    );
  }

  return (
    <div className="stack">
      <div className="card">
        <div className="dash-header">
          <div>
            <Link to="/" className="btn-ghost" style={{ paddingLeft: 0, marginBottom: '0.35rem' }}>
              <ArrowLeft size={14} />
              <span>Back to Shortener</span>
            </Link>
            <h1 style={{ margin: 0, fontSize: '1.4rem' }}>
              Analytics: <span className="mono" style={{ color: 'var(--iris-link)' }}>/{code}</span>
            </h1>
          </div>
          <div className="result-actions">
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
              onClick={() => void load(code)}
              disabled={loading}
            >
              {!loading && <RefreshCw size={14} aria-hidden="true" />}
              <span>Refresh</span>
            </Button>
            {data && !confirmDelete && (
              <Button
                type="button"
                variant="danger-outline"
                onClick={() => setConfirmDelete(true)}
              >
                <Trash2 size={14} aria-hidden="true" />
                <span>Delete link</span>
              </Button>
            )}
            {data && confirmDelete && (
              <>
                <Button
                  type="button"
                  variant="secondary"
                  onClick={() => setConfirmDelete(false)}
                  disabled={deleting}
                >
                  Cancel
                </Button>
                <Button
                  type="button"
                  variant="danger"
                  state={deleting ? 'loading' : 'idle'}
                  onClick={() => void handleDelete()}
                  disabled={deleting}
                >
                  {!deleting && <Trash2 size={14} aria-hidden="true" />}
                  <span>{deleting ? 'Deleting...' : 'Confirm delete'}</span>
                </Button>
              </>
            )}
          </div>
        </div>

        {error && (
          <div className="alert-error" role="alert">
            {error}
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
              <Sparkles size={15} color="var(--iris-link)" aria-hidden="true" />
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
              <span className="kpi-label">Peak Day</span>
              <strong className="kpi-value">
                {peakDay ? `${peakDay.clicks} (${peakDay.date})` : '—'}
              </strong>
            </div>
            <div className="card kpi-card">
              <span className="kpi-label">Active Days</span>
              <strong className="kpi-value">{data.dailyClicks.length}</strong>
            </div>
            <div className="card kpi-card">
              <span className="kpi-label">Avg / Active Day</span>
              <strong className="kpi-value">{avgDailyClicks}</strong>
            </div>
          </div>

          <section className="card">
            <h2 className="section-title">Daily Clicks</h2>
            {chronologicalDaily.length === 0 ? (
              <p style={{ color: 'var(--muted)', margin: 0 }}>No clicks recorded yet.</p>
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
            {data.recentActivity.length === 0 ? (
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
                    {data.recentActivity.map((ev) => (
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
    </div>
  );
}
