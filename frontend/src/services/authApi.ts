import type { ApiErrorResponse, AuthResponse } from '../types/api';

export const SESSION_HINT_KEY = 'rapidurl_has_session';

let inMemoryAccessToken: string | null = null;
let inflightRefresh: Promise<AuthResponse | null> | null = null;
const expiredListeners = new Set<() => void>();

export function subscribeSessionExpired(listener: () => void): () => void {
  expiredListeners.add(listener);
  return () => expiredListeners.delete(listener);
}

function notifySessionExpired(): void {
  expiredListeners.forEach((fn) => fn());
}

export function getAccessToken(): string | null {
  return inMemoryAccessToken;
}

export function setAccessToken(token: string | null): void {
  inMemoryAccessToken = token;
}

function setSessionHint(active: boolean): void {
  try {
    if (active) {
      localStorage.setItem(SESSION_HINT_KEY, '1');
    } else {
      localStorage.removeItem(SESSION_HINT_KEY);
    }
  } catch {
    // Ignore storage errors
  }
}

export function hasSessionHint(): boolean {
  try {
    return localStorage.getItem(SESSION_HINT_KEY) === '1';
  } catch {
    return false;
  }
}

async function parseErrorMessage(response: Response, fallback: string): Promise<string> {
  try {
    const errBody = (await response.json()) as Partial<ApiErrorResponse>;
    if (errBody.message) {
      return errBody.message;
    }
  } catch {
    // Ignore parse errors
  }
  return fallback;
}

export async function loginUser(email: string, password: string): Promise<AuthResponse> {
  const response = await fetch('/api/v1/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    credentials: 'include',
    body: JSON.stringify({ email, password }),
  });

  if (!response.ok) {
    throw new Error(await parseErrorMessage(response, 'Invalid email or password'));
  }

  const data = (await response.json()) as AuthResponse;
  inMemoryAccessToken = data.accessToken;
  setSessionHint(true);
  return data;
}

export async function registerUser(
  email: string,
  password: string,
  displayName: string
): Promise<AuthResponse> {
  const response = await fetch('/api/v1/auth/register', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    credentials: 'include',
    body: JSON.stringify({ email, password, displayName }),
  });

  if (!response.ok) {
    throw new Error(await parseErrorMessage(response, 'Registration failed'));
  }

  const data = (await response.json()) as AuthResponse;
  inMemoryAccessToken = data.accessToken;
  setSessionHint(true);
  return data;
}

export async function refreshSession(): Promise<AuthResponse | null> {
  if (inflightRefresh) {
    return inflightRefresh;
  }

  inflightRefresh = (async () => {
    try {
      const response = await fetch('/api/v1/auth/refresh', {
        method: 'POST',
        credentials: 'include',
      });
      if (!response.ok) {
        inMemoryAccessToken = null;
        setSessionHint(false);
        return null;
      }
      const data = (await response.json()) as AuthResponse;
      inMemoryAccessToken = data.accessToken;
      setSessionHint(true);
      return data;
    } catch {
      return null;
    } finally {
      inflightRefresh = null;
    }
  })();

  return inflightRefresh;
}

export async function logoutUser(): Promise<void> {
  inMemoryAccessToken = null;
  setSessionHint(false);
  try {
    await fetch('/api/v1/auth/logout', {
      method: 'POST',
      credentials: 'include',
    });
  } catch {
    // Best-effort server logout
  }
}

export async function authorizedFetch(input: string, init?: RequestInit): Promise<Response> {
  const token = inMemoryAccessToken;
  if (!token) {
    return init ? fetch(input, init) : fetch(input);
  }

  const headers = new Headers(init?.headers);
  headers.set('Authorization', `Bearer ${token}`);
  const firstResponse = await fetch(input, { ...init, headers });

  if (firstResponse.status !== 401) {
    return firstResponse;
  }

  const refreshed = await refreshSession();
  if (!refreshed) {
    notifySessionExpired();
    return firstResponse;
  }

  const retryHeaders = new Headers(init?.headers);
  retryHeaders.set('Authorization', `Bearer ${refreshed.accessToken}`);
  return fetch(input, { ...init, headers: retryHeaders });
}
