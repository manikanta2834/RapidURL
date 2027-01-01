import { useState, type FormEvent } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { Loader2, Lock, UserPlus } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

interface AuthPageProps {
  mode: 'login' | 'register';
}

function getSafeRedirect(raw: string | null): string {
  if (!raw || !raw.startsWith('/') || raw.startsWith('//')) {
    return '/';
  }
  return raw;
}

export default function AuthPage({ mode }: AuthPageProps) {
  const { login, register } = useAuth();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const isRegister = mode === 'register';
  const redirectTarget = getSafeRedirect(searchParams.get('redirect'));

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    if (loading) return;

    if (!email.trim() || !password) {
      setError('Email and password are required.');
      return;
    }
    if (isRegister && displayName.trim().length < 2) {
      setError('Display name must be at least 2 characters.');
      return;
    }

    setError(null);
    setLoading(true);
    try {
      if (isRegister) {
        await register(email.trim(), password, displayName.trim());
      } else {
        await login(email.trim(), password);
      }
      navigate(redirectTarget, { replace: true });
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Authentication failed.');
    } finally {
      setLoading(false);
    }
  }

  return (
    <section className="card" style={{ maxWidth: 460, margin: '1rem auto 0' }}>
      <div className="hero-eyebrow">
        {isRegister ? <UserPlus size={13} /> : <Lock size={13} />}
        <span>{isRegister ? 'Create Account' : 'Account Sign In'}</span>
      </div>
      <h1 className="hero-title" style={{ fontSize: '1.45rem' }}>
        {isRegister ? 'Create your RapidURL account' : 'Sign in to RapidURL'}
      </h1>
      <p className="hero-subtitle" style={{ marginBottom: '1.1rem' }}>
        {isRegister
          ? 'Save your shortened links, inspect private analytics, and manage spike alerts.'
          : 'Access your link history, private click analytics, and AI traffic insights.'}
      </p>

      <form onSubmit={handleSubmit} className="stack" style={{ gap: '0.85rem' }} noValidate>
        {isRegister && (
          <div>
            <label htmlFor="auth-name" className="kpi-label" style={{ display: 'block', marginBottom: '0.35rem' }}>
              Display Name
            </label>
            <input
              id="auth-name"
              type="text"
              className="input"
              placeholder="Manikanta"
              value={displayName}
              onChange={(e) => setDisplayName(e.target.value)}
              disabled={loading}
              required
            />
          </div>
        )}

        <div>
          <label htmlFor="auth-email" className="kpi-label" style={{ display: 'block', marginBottom: '0.35rem' }}>
            Email
          </label>
          <input
            id="auth-email"
            type="email"
            className="input"
            placeholder="you@example.com"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            disabled={loading}
            required
          />
        </div>

        <div>
          <label htmlFor="auth-password" className="kpi-label" style={{ display: 'block', marginBottom: '0.35rem' }}>
            Password
          </label>
          <input
            id="auth-password"
            type="password"
            className="input"
            placeholder={isRegister ? '8+ chars (A-Z, a-z, 0-9/symbol)' : 'Enter your password'}
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            disabled={loading}
            required
          />
        </div>

        {error && (
          <div className="alert-error" role="alert" style={{ marginTop: 0 }}>
            {error}
          </div>
        )}

        <button type="submit" className="btn-primary" disabled={loading}>
          {loading ? (
            <>
              <Loader2 size={15} className="spin" />
              <span>{isRegister ? 'Creating account...' : 'Signing in...'}</span>
            </>
          ) : (
            <span>{isRegister ? 'Create Account' : 'Sign In'}</span>
          )}
        </button>
      </form>

      <p className="meta-text" style={{ marginTop: '1rem' }}>
        {isRegister ? 'Already have an account? ' : "Don't have an account? "}
        <Link
          to={isRegister ? `/login?redirect=${encodeURIComponent(redirectTarget)}` : `/register?redirect=${encodeURIComponent(redirectTarget)}`}
          style={{ color: '#a5b4fc', fontWeight: 600 }}
        >
          {isRegister ? 'Sign in' : 'Create one'}
        </Link>
      </p>
    </section>
  );
}
