import { lazy, Suspense, useState } from 'react';
import { BrowserRouter, Link, Route, Routes } from 'react-router-dom';
import { Link2 } from 'lucide-react';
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
            <Link2 size={22} color="#818cf8" />
            <span>RapidURL</span>
          </Link>
          <div className="header-actions">
            <Link to="/dashboard" className="btn-ghost">
              Analytics
            </Link>
            <span className="badge">Distributed Edge UI</span>
          </div>
        </header>
        <Suspense fallback={<div className="card">Loading analytics...</div>}>
          <Routes>
            <Route
              path="/"
              element={
                <HomePage links={links} onAddLink={addLink} onClearLinks={clearLinks} />
              }
            />
            <Route
              path="/dashboard"
              element={<AnalyticsDashboard onDeleted={removeLink} />}
            />
            <Route
              path="/dashboard/:code"
              element={<AnalyticsDashboard onDeleted={removeLink} />}
            />
          </Routes>
        </Suspense>
      </div>
    </BrowserRouter>
  );
}

export default App;
