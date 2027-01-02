import { Component, lazy, Suspense, useEffect, useMemo, useState, type ReactNode } from 'react';
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router-dom';
import { RecentLinksList } from './components/RecentLinksList';
import { ShortenerForm } from './components/ShortenerForm';
import { Navbar } from './components/ui/Navbar';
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

class RouteErrorBoundary extends Component<
  { children: ReactNode },
  { hasError: boolean; message: string }
> {
  constructor(props: { children: ReactNode }) {
    super(props);
    this.state = { hasError: false, message: '' };
  }

  static getDerivedStateFromError(error: Error) {
    return { hasError: true, message: error.message || 'Unable to load this page.' };
  }

  render() {
    if (this.state.hasError) {
      return (
        <section className="card stack" role="alert">
          <h2 style={{ margin: 0 }}>Something went wrong</h2>
          <p style={{ margin: 0, color: 'var(--body)' }}>{this.state.message}</p>
          <div>
            <button
              type="button"
              className="btn-primary"
              onClick={() => window.location.reload()}
            >
              Reload page
            </button>
          </div>
        </section>
      );
    }
    return this.props.children;
  }
}

export function App() {
  const { links, addLink, clearLinks, removeLink, updateLink } = useRecentLinks();

  return (
    <AuthProvider>
      <BrowserRouter>
        <div className="container">
          <Navbar />
          <RouteErrorBoundary>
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
                    <AnalyticsDashboard
                      onDeleted={removeLink}
                      onUpdated={updateLink}
                      recentLinks={links}
                    />
                  </RequireAuth>
                }
              />
              <Route
                path="/dashboard/:code"
                element={
                  <RequireAuth>
                    <AnalyticsDashboard
                      onDeleted={removeLink}
                      onUpdated={updateLink}
                      recentLinks={links}
                    />
                  </RequireAuth>
                }
              />
            </Routes>
          </Suspense>
          </RouteErrorBoundary>
        </div>
      </BrowserRouter>
    </AuthProvider>
  );
}

export default App;
