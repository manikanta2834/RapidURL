import { lazy, Suspense, useState } from 'react';
import { BrowserRouter, Link, NavLink, Route, Routes } from 'react-router-dom';
import { BarChart3, Link2, Sparkles } from 'lucide-react';
import { RecentLinksList } from './components/RecentLinksList';
import { ShortResultCard } from './components/ShortResultCard';
import { ShortenerForm } from './components/ShortenerForm';
import { useRecentLinks } from './hooks/useRecentLinks';
import type { ShortenResponse } from './types/api';

const AnalyticsDashboard = lazy(() => import('./pages/AnalyticsDashboard'));

interface HomePageProps {
  links: ShortenResponse[];
  onAddLink: (item: ShortenResponse) => void;
  onClearLinks: () => void;
}

function HomePage({ links, onAddLink, onClearLinks }: HomePageProps) {
  const [latest, setLatest] = useState<ShortenResponse | null>(null);

  function handleCreated(created: ShortenResponse) {
    setLatest(created);
    onAddLink(created);
  }

  return (
    <div className="stack">
      <ShortenerForm onSuccess={handleCreated} />
      {latest && <ShortResultCard result={latest} />}
      <RecentLinksList links={links} onClear={onClearLinks} />
    </div>
  );
}

export function App() {
  const { links, addLink, clearLinks, removeLink } = useRecentLinks();

  return (
    <BrowserRouter>
      <div className="container">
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
            <span className="badge">Distributed Edge UI</span>
          </div>
        </header>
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
                <HomePage links={links} onAddLink={addLink} onClearLinks={clearLinks} />
              }
            />
            <Route
              path="/dashboard"
              element={<AnalyticsDashboard onDeleted={removeLink} recentLinks={links} />}
            />
            <Route
              path="/dashboard/:code"
              element={<AnalyticsDashboard onDeleted={removeLink} recentLinks={links} />}
            />
          </Routes>
        </Suspense>
      </div>
    </BrowserRouter>
  );
}

export default App;
