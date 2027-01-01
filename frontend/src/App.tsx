import { lazy, Suspense, useEffect, useMemo, useState, type ReactNode } from 'react';
import { BrowserRouter, Link, NavLink, Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { BarChart3, Link2, Sparkles } from 'lucide-react';
import { RecentLinksList } from './components/RecentLinksList';
import { ShortenerForm } from './components/ShortenerForm';
import { AuthProvider, useAuth } from './context/AuthContext';
import { useRecentLinks } from './hooks/useRecentLinks';
import { getMyLinks } from './services/urlApi';
import type { ShortenResponse } from './types/api';

const AnalyticsDashboard = lazy(() => import('./pages/AnalyticsDashboard'));
const AuthPage = lazy(() => import('./pages/AuthPage'));
const ShortResultCard = lazy(() =>
  import('./components/ShortResultCard').then((m) => ({ default: m.ShortResultCard }))
);

function RequireAuth({ children }: { children: ReactNode }) {
  const { user, loading } = useAuth();
  const location = useLocation();

  if (loading) {
    return (
      <div className="card stack" aria-busy="true">
        <div className="skeleton" style={{ height: 28, width: '42%' }} />
        <div className="skeleton" style={{ height: 84, width: '100%' }} />
      </div>
    );
  }

  if (!user) {
    const redirect = encodeURIComponent(`${location.pathname}${location.search}`);
    return <Navigate to={`/login?redirect=${redirect}`} replace />;
  }

  return <>{children}</>;
}

interface HomePageProps {
  links: ShortenResponse[];
  onAddLink: (item: ShortenResponse) => void;
  onClearLinks: () => void;
}

export function HomePage({ links, onAddLink, onClearLinks }: HomePageProps) {
  const { user } = useAuth();
  const [latest, setLatest] = useState<ShortenResponse | null>(null);
  const [serverLinks, setServerLinks] = useState<ShortenResponse[]>([]);

  useEffect(() => {
    if (!user) {
      setServerLinks([]);
      return;
    }
    let active = true;
    void getMyLinks(0, 20)
      .then((res) => {
        if (active) setServerLinks(res.items);
      })
      .catch(() => {
        // Keep local links if fetch fails
      });
    return () => {
      active = false;
    };
  }, [user]);

  const mergedLinks = useMemo(() => {
    if (!user || serverLinks.length === 0) return links;
    const seen = new Set(serverLinks.map((item) => item.code));
    return [...serverLinks, ...links.filter((item) => !seen.has(item.code))];
  }, [user, serverLinks, links]);

  function handleCreated(created: ShortenResponse) {
    setLatest(created);
    onAddLink(created);
    if (user) {
      setServerLinks((prev) => [created, ...prev.filter((item) => item.code !== created.code)]);
    }
  }

  return (
    <div className="stack">
      <ShortenerForm onSuccess={handleCreated} />
      {latest && (
        <Suspense fallback={null}>
          <ShortResultCard result={latest} />
        </Suspense>
      )}
      <RecentLinksList links={mergedLinks} onClear={onClearLinks} />
    </div>
  );
}

function HeaderBar() {
  const { user, logout } = useAuth();

  return (
    <header className="header">
      <Link to="/" className="brand">
        <span className="brand-mark" aria-hidden="true">
          <Link2 size={18} color="#a5b4fc" />
        </span>
        <span>RapidURL</span>
      </Link>
      <div className="header-actions">
        <nav className="nav-pills" aria-label="Primary navigation">
          <NavLink
            to="/"
            end
            className={({ isActive }) => `nav-link ${isActive ? 'nav-link-active' : ''}`}
          >
            <Sparkles size={14} />
            <span>Shortener</span>
          </NavLink>
          <NavLink
            to="/dashboard"
            className={({ isActive }) => `nav-link ${isActive ? 'nav-link-active' : ''}`}
          >
            <BarChart3 size={14} />
            <span>Analytics</span>
          </NavLink>
        </nav>
        {user ? (
          <>
            <span className="badge badge-accent" title={user.email}>
              {user.displayName}
            </span>
            <button type="button" className="btn-ghost" onClick={() => void logout()}>
              Logout
            </button>
          </>
        ) : (
          <Link to="/login" className="btn-secondary" style={{ padding: '0.38rem 0.75rem', fontSize: '0.84rem' }}>
            Sign in
          </Link>
        )}
        <span className="badge">Distributed Edge UI</span>
      </div>
    </header>
  );
}

export function App() {
  const { links, addLink, clearLinks, removeLink } = useRecentLinks();

  return (
    <AuthProvider>
      <BrowserRouter>
        <div className="container">
          <HeaderBar />
          <Suspense
            fallback={
              <div className="card stack" aria-busy="true">
                <div className="skeleton" style={{ height: 28, width: '42%' }} />
                <div className="skeleton" style={{ height: 84, width: '100%' }} />
              </div>
            }
          >
            <Routes>
              <Route
                path="/"
                element={
                  <RequireAuth>
                    <HomePage links={links} onAddLink={addLink} onClearLinks={clearLinks} />
                  </RequireAuth>
                }
              />
              <Route path="/login" element={<AuthPage mode="login" />} />
              <Route path="/register" element={<AuthPage mode="register" />} />
              <Route
                path="/dashboard"
                element={
                  <RequireAuth>
                    <AnalyticsDashboard onDeleted={removeLink} recentLinks={links} />
                  </RequireAuth>
                }
              />
              <Route
                path="/dashboard/:code"
                element={
                  <RequireAuth>
                    <AnalyticsDashboard onDeleted={removeLink} recentLinks={links} />
                  </RequireAuth>
                }
              />
            </Routes>
          </Suspense>
        </div>
      </BrowserRouter>
    </AuthProvider>
  );
}

export default App;
