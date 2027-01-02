import { Link, NavLink } from 'react-router-dom';
import { BarChart3, Link2, Sparkles } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { Button } from './Button';

export function Navbar() {
  const { user, logout } = useAuth();

  return (
    <header className="header">
      <Link to="/" className="brand">
        <span className="brand-mark" aria-hidden="true">
          <Link2 size={17} color="var(--on-teal)" />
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
            <Sparkles size={14} aria-hidden="true" />
            <span>Shortener</span>
          </NavLink>
          {user && (
            <NavLink
              to="/dashboard"
              className={({ isActive }) => `nav-link ${isActive ? 'nav-link-active' : ''}`}
            >
              <BarChart3 size={14} aria-hidden="true" />
              <span>Analytics</span>
            </NavLink>
          )}
        </nav>

        {user ? (
          <div className="header-user">
            <span className="badge badge-mint" title={user.email}>
              {user.displayName}
            </span>
            <Button variant="ghost" onClick={() => void logout()}>
              Logout
            </Button>
          </div>
        ) : (
          <NavLink
            to="/register"
            className={({ isActive }) => `nav-cta ${isActive ? 'nav-cta-active' : ''}`}
          >
            Create account
          </NavLink>
        )}
      </div>
    </header>
  );
}
