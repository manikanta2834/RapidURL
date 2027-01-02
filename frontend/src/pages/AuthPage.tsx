import { lazy, Suspense, useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { Check, Circle } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { Button, type ButtonState } from '../components/ui/Button';
import { Card } from '../components/ui/Card';
import { Input } from '../components/ui/Input';
import {
  StaticCompressionFallback,
  type SceneState,
} from '../components/three/StaticCompressionFallback';

const CompressionScene = lazy(() => import('../components/three/CompressionScene'));

interface AuthPageProps {
  mode: 'login' | 'register';
}

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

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
  const submittingRef = useRef(false);

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [displayName, setDisplayName] = useState('');

  const [emailError, setEmailError] = useState<string | null>(null);
  const [passwordError, setPasswordError] = useState<string | null>(null);
  const [nameError, setNameError] = useState<string | null>(null);
  const [formError, setFormError] = useState<string | null>(null);

  const [emailDirty, setEmailDirty] = useState(false);
  const [passwordDirty, setPasswordDirty] = useState(false);
  const [nameDirty, setNameDirty] = useState(false);

  const [buttonState, setButtonState] = useState<ButtonState>('idle');
  const [isFieldFocused, setIsFieldFocused] = useState(false);
  const [showVisualScene, setShowVisualScene] = useState<boolean>(() =>
    typeof window !== 'undefined' && typeof window.matchMedia === 'function'
      ? window.matchMedia('(min-width: 641px)').matches
      : true
  );
  const navTimerRef = useRef<number | null>(null);

  useEffect(() => {
    setEmailError(null);
    setPasswordError(null);
    setNameError(null);
    setEmailDirty(false);
    setPasswordDirty(false);
    setNameDirty(false);
    setFormError(null);
    setButtonState('idle');
    submittingRef.current = false;
    const firstFieldId = mode === 'register' ? 'auth-name' : 'auth-email';
    window.requestAnimationFrame(() => {
      document.getElementById(firstFieldId)?.focus();
    });
  }, [mode]);

  useEffect(() => {
    if (typeof window === 'undefined' || typeof window.matchMedia !== 'function') return;
    const mq = window.matchMedia('(min-width: 641px)');
    const onChange = (e: MediaQueryListEvent) => setShowVisualScene(e.matches);
    mq.addEventListener('change', onChange);
    return () => mq.removeEventListener('change', onChange);
  }, []);

  useEffect(() => {
    return () => {
      if (navTimerRef.current !== null) {
        window.clearTimeout(navTimerRef.current);
      }
    };
  }, []);

  const isRegister = mode === 'register';
  const redirectTarget = getSafeRedirect(searchParams.get('redirect'));

  const sceneState: SceneState =
    buttonState === 'success'
      ? 'success'
      : buttonState === 'loading'
        ? 'submitting'
        : isFieldFocused
          ? 'focused'
          : 'idle';

  function validateEmail(value: string): string | null {
    const trimmed = value.trim();
    if (!trimmed) return 'Enter your email address.';
    if (trimmed.length > 255) return 'Email must not exceed 255 characters.';
    if (!EMAIL_RE.test(trimmed)) return 'Enter a valid email address.';
    return null;
  }

  function validatePassword(value: string): string | null {
    if (!value) return 'Enter your password.';
    if (isRegister) {
      if (value.length < 8 || value.length > 72) {
        return 'Password must be between 8 and 72 characters.';
      }
      if (!/[a-z]/.test(value) || !/[A-Z]/.test(value) || !/[\d\W_]/.test(value)) {
        return 'Include at least one uppercase letter, one lowercase letter, and one digit or symbol.';
      }
    }
    return null;
  }

  function validateDisplayName(value: string): string | null {
    if (!isRegister) return null;
    const trimmed = value.trim();
    if (trimmed.length < 2) return 'Display name must be at least 2 characters.';
    if (trimmed.length > 80) return 'Display name must not exceed 80 characters.';
    return null;
  }

  const passwordRules = [
    { label: '8–72 characters', met: password.length >= 8 && password.length <= 72 },
    { label: 'Uppercase & lowercase', met: /[A-Z]/.test(password) && /[a-z]/.test(password) },
    { label: 'Number or symbol', met: /[\d\W_]/.test(password) },
  ];

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    if (submittingRef.current || buttonState !== 'idle') return;

    const eErr = validateEmail(email);
    const pErr = validatePassword(password);
    const nErr = validateDisplayName(displayName);
    setEmailError(eErr);
    setPasswordError(pErr);
    setNameError(nErr);

    if (eErr || pErr || nErr) {
      return;
    }

    submittingRef.current = true;
    setFormError(null);
    setButtonState('loading');

    try {
      if (isRegister) {
        await register(email.trim(), password, displayName.trim());
      } else {
        await login(email.trim(), password);
      }
      setButtonState('success');
      navTimerRef.current = window.setTimeout(() => {
        navigate(redirectTarget, { replace: true });
      }, 280);
    } catch (err) {
      setFormError(err instanceof Error ? err.message : 'Authentication failed.');
      setButtonState('idle');
      submittingRef.current = false;
    }
  }

  return (
    <div className="auth-split">
      {showVisualScene && (
        <section className="auth-visual" aria-label="RapidURL edge compression visual">
          <div className="auth-visual-inner">
            <h1 className="auth-visual-headline">Long links in. Clean links out.</h1>
            <div className="scene-frame">
              <Suspense fallback={<StaticCompressionFallback state={sceneState} />}>
                <CompressionScene state={sceneState} />
              </Suspense>
            </div>
          </div>
        </section>
      )}

      <section className="auth-form-col">
        <Card className="auth-card">
          <h2 className="auth-title">{isRegister ? 'Create your account' : 'Sign in to RapidURL'}</h2>
          <p className="auth-subtitle">
            {isRegister
              ? 'Save your shortened links, inspect click analytics, and manage spike alerts.'
              : 'Access your shortened links, click analytics, and AI traffic insights.'}
          </p>

          <form
            onSubmit={handleSubmit}
            className="stack"
            style={{ gap: '1rem' }}
            noValidate
            onFocusCapture={() => setIsFieldFocused(true)}
            onBlurCapture={(e) => {
              if (!e.currentTarget.contains(e.relatedTarget as Node | null)) {
                setIsFieldFocused(false);
              }
            }}
          >
            {isRegister && (
              <Input
                id="auth-name"
                label="Display name"
                type="text"
                autoFocus
                autoComplete="name"
                placeholder="Manikanta"
                value={displayName}
                error={nameError}
                onChange={(e) => {
                  setDisplayName(e.target.value);
                  setNameDirty(true);
                  if (nameError) setNameError(null);
                }}
                onBlur={() => {
                  if (nameDirty) setNameError(validateDisplayName(displayName));
                }}
                disabled={buttonState !== 'idle'}
                required
              />
            )}

            <Input
              id="auth-email"
              label="Email"
              type="email"
              autoFocus={!isRegister}
              autoComplete="email"
              placeholder="you@example.com"
              value={email}
              error={emailError}
              onChange={(e) => {
                setEmail(e.target.value);
                setEmailDirty(true);
                if (emailError) setEmailError(null);
              }}
              onBlur={() => {
                if (emailDirty) setEmailError(validateEmail(email));
              }}
              disabled={buttonState !== 'idle'}
              required
            />

            <Input
              id="auth-password"
              label="Password"
              isPassword
              autoComplete={isRegister ? 'new-password' : 'current-password'}
              placeholder={isRegister ? 'Create a strong password' : 'Enter your password'}
              value={password}
              error={passwordError}
              onChange={(e) => {
                setPassword(e.target.value);
                setPasswordDirty(true);
                if (passwordError) setPasswordError(null);
              }}
              onBlur={() => {
                if (passwordDirty) setPasswordError(validatePassword(password));
              }}
              disabled={buttonState !== 'idle'}
              required
            />

            {isRegister && (
              <ul className="password-rules" aria-label="Password requirements">
                {passwordRules.map((rule) => (
                  <li
                    key={rule.label}
                    className={`password-rule ${rule.met ? 'password-rule-met' : ''}`}
                    aria-label={`${rule.label}: ${rule.met ? 'met' : 'not met'}`}
                  >
                    {rule.met ? (
                      <Check size={13} aria-hidden="true" />
                    ) : (
                      <Circle size={11} aria-hidden="true" />
                    )}
                    <span>{rule.label}</span>
                  </li>
                ))}
              </ul>
            )}

            {formError && (
              <div className="alert-error" role="alert">
                {formError}
              </div>
            )}

            <Button type="submit" variant="primary" state={buttonState} fullWidth>
              {buttonState === 'loading'
                ? isRegister
                  ? 'Creating account...'
                  : 'Signing in...'
                : buttonState === 'success'
                  ? isRegister
                    ? 'Account created'
                    : 'Signed in'
                  : isRegister
                    ? 'Create account'
                    : 'Sign in'}
            </Button>
          </form>

          <p className="auth-switch">
            {isRegister ? 'Already have an account? ' : 'Need an account? '}
            <Link to={isRegister ? '/login' : '/register'} className="text-link">
              {isRegister ? 'Sign in' : 'Create account'}
            </Link>
          </p>
        </Card>
      </section>
    </div>
  );
}
