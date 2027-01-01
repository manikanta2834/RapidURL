import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App';
import { authorizedFetch, setAccessToken } from './services/authApi';

describe('Frontend Authentication & Protected Routes', () => {
  beforeEach(() => {
    localStorage.clear();
    setAccessToken(null);
    window.history.pushState({}, '', '/');
    vi.restoreAllMocks();
  });

  it('redirects unauthenticated /dashboard access to /login and restores route after sign in', async () => {
    window.history.pushState({}, '', '/dashboard/6LAze');

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = typeof input === 'string' ? input : input.toString();
      if (url === '/api/v1/auth/login') {
        return new Response(
          JSON.stringify({
            accessToken: 'jwt-123',
            expiresInSeconds: 900,
            user: {
              id: 'u-1',
              email: 'alice@example.com',
              displayName: 'Alice',
              role: 'USER',
            },
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      if (url === '/api/v1/analytics/6LAze') {
        return new Response(
          JSON.stringify({
            shortCode: '6LAze',
            totalClicks: 4,
            dailyClicks: [],
            recentActivity: [],
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      return new Response(null, { status: 404 });
    });

    render(<App />);

    await waitFor(
      () => {
        expect(screen.getByText('Sign in to RapidURL')).toBeInTheDocument();
      },
      { timeout: 5000 }
    );

    fireEvent.change(screen.getByLabelText('Email'), {
      target: { value: 'alice@example.com' },
    });
    fireEvent.change(screen.getByLabelText('Password'), {
      target: { value: 'StrongPass123!' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Sign In' }));

    await waitFor(
      () => {
        expect(screen.getByText('Total Clicks')).toBeInTheDocument();
      },
      { timeout: 5000 }
    );
    expect(screen.getByText('Alice')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Logout/i }));
    await waitFor(() => {
      expect(screen.getByText('Sign in')).toBeInTheDocument();
    });
  });

  it('deduplicates concurrent 401 refresh calls via single-flight mutex', async () => {
    setAccessToken('expired-jwt');
    let refreshCalls = 0;

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = typeof input === 'string' ? input : input.toString();
      if (url === '/api/v1/auth/refresh') {
        refreshCalls += 1;
        return new Response(
          JSON.stringify({
            accessToken: 'fresh-jwt',
            expiresInSeconds: 900,
            user: {
              id: 'u-1',
              email: 'alice@example.com',
              displayName: 'Alice',
              role: 'USER',
            },
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }

      const auth = new Headers(init?.headers).get('Authorization');
      if (auth === 'Bearer fresh-jwt') {
        return new Response(JSON.stringify({ ok: true }), { status: 200 });
      }
      return new Response(null, { status: 401 });
    });

    const [res1, res2] = await Promise.all([
      authorizedFetch('/api/v1/urls/me'),
      authorizedFetch('/api/v1/analytics/6LAze'),
    ]);

    expect(res1.status).toBe(200);
    expect(res2.status).toBe(200);
    expect(refreshCalls).toBe(1);
  });

  it('renders Admin System Health card on /dashboard for ADMIN users', async () => {
    window.history.pushState({}, '', '/dashboard');
    localStorage.setItem('rapidurl_has_session', '1');

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = typeof input === 'string' ? input : input.toString();
      if (url === '/api/v1/auth/refresh') {
        return new Response(
          JSON.stringify({
            accessToken: 'admin-jwt',
            expiresInSeconds: 900,
            user: {
              id: 'admin-1',
              email: 'admin@example.com',
              displayName: 'Admin',
              role: 'ADMIN',
            },
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      if (url === '/api/v1/admin/system-metrics') {
        return new Response(
          JSON.stringify({
            urlsCreated: 42,
            redirects: 1200,
            cacheHits: 1140,
            cacheMisses: 60,
            cacheHitRatioPercent: 95.0,
            rateLimitRejected: 3,
            analyticsPublishFailures: 0,
            postgresStatus: 'UP',
            redisStatus: 'UP',
          }),
          { status: 200, headers: { 'Content-Type': 'application/json' } }
        );
      }
      return new Response(null, { status: 404 });
    });

    render(<App />);

    await waitFor(() => {
      expect(screen.getByLabelText('Admin System Health')).toBeInTheDocument();
    });
    expect(screen.getByText('95%')).toBeInTheDocument();
    expect(screen.getByText('PostgreSQL: UP')).toBeInTheDocument();
    expect(screen.getByText('Redis: UP')).toBeInTheDocument();
  });
});
