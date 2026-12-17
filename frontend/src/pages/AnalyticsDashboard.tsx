import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, RefreshCw, Search, Trash2 } from 'lucide-react';
import { deleteShortUrl, getAnalytics } from '../services/urlApi';
import type { AnalyticsResponse } from '../types/api';

interface AnalyticsDashboardProps {
  onDeleted: (code: string) => void;
}

export default function AnalyticsDashboard({ onDeleted }: AnalyticsDashboardProps) {
  const { code } = useParams<{ code: string }>();
  const navigate = useNavigate();

  const [lookupCode, setLookupCode] = useState(code ?? '');
  const [data, setData] = useState<AnalyticsResponse | null>(null);
  const [loading, setLoading] = useState(Boolean(code));
  const [error, setError] = useState<string | null>(null);
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [deleting, setDeleting] = useState(false);

  const load = useCallback(async (targetCode: string) => {
    setLoading(true);
    setError(null);
    try {
      const res = await getAnalytics(targetCode);
      setData(res);
    } catch (err) {
      setData(null);
      setError(err instanceof Error ? err.message : 'Unable to load analytics.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (code) {
      setLookupCode(code);
      setConfirmDelete(false);
      void load(code);
    } else {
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

  if (!code) {
    return (
      <div className="card">
        <div className="dash-header">
          <h1 style={{ margin: 0, fontSize: '1.35rem' }}>Click Analytics Lookup</h1>
          <Link to="/" className="btn-secondary">
            <ArrowLeft size={15} />
            <span>Back</span>
          </Link>
        </div>
        <form onSubmit={handleLookup} className="form-row" style={{ marginTop: '1rem' }}>
          <input
            type="text"
            className="input"
            placeholder="Enter short code (e.g. 6LAze)"
            aria-label="Short code"
            value={lookupCode}
            onChange={(e) => setLookupCode(e.target.value)}
          />
          <button type="submit" className="btn-primary">
            <Search size={15} />
            <span>View Analytics</span>
          </button>
        </form>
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
              Analytics: <span style={{ color: '#a5b4fc' }}>/{code}</span>
            </h1>
          </div>
          <div className="result-actions">
            <button
              type="button"
              className="btn-secondary"
              onClick={() => void load(code)}
              disabled={loading}
            >
              <RefreshCw size={14} className={loading ? 'spin' : ''} />
              <span>Refresh</span>
            </button>
            {data && !confirmDelete && (
              <button
                type="button"
                className="btn-danger-outline"
                onClick={() => setConfirmDelete(true)}
              >
                <Trash2 size={14} />
                <span>Delete Link</span>
              </button>
            )}
            {data && confirmDelete && (
              <>
                <button
                  type="button"
                  className="btn-secondary"
                  onClick={() => setConfirmDelete(false)}
                  disabled={deleting}
                >
                  Cancel
                </button>
                <button
                  type="button"
                  className="btn-danger"
                  onClick={() => void handleDelete()}
                  disabled={deleting}
                >
                  <Trash2 size={14} />
                  <span>{deleting ? 'Deleting...' : 'Confirm Delete'}</span>
                </button>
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
          </div>

          <section className="card">
            <h2 className="section-title">Daily Clicks</h2>
            {chronologicalDaily.length === 0 ? (
              <p style={{ color: 'var(--muted)', margin: 0 }}>No clicks recorded yet.</p>
            ) : (
              <div className="bar-chart" role="img" aria-label="Daily clicks bar chart">
                {chronologicalDaily.map((item) => {
                  const pct = Math.max(8, Math.round((item.clicks / maxDailyClicks) * 100));
                  return (
                    <div key={item.date} className="bar-col" title={`${item.date}: ${item.clicks} clicks`}>
                      <span className="bar-count">{item.clicks}</span>
                      <div className="bar-track">
                        <div className="bar-fill" style={{ height: `${pct}%` }} />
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
                        <td>{new Date(ev.timestamp).toLocaleString()}</td>
                        <td>{ev.referrer || 'Direct'}</td>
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
        </>
      )}
    </div>
  );
}
