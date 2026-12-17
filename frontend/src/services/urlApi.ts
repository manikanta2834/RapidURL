import type { AnalyticsResponse, ApiErrorResponse, ShortenRequest, ShortenResponse } from '../types/api';

export class RateLimitError extends Error {
  readonly retryAfterSeconds: number;

  constructor(retryAfterSeconds: number, message: string) {
    super(message);
    this.name = 'RateLimitError';
    this.retryAfterSeconds = retryAfterSeconds;
  }
}

export async function shortenUrl(request: ShortenRequest): Promise<ShortenResponse> {
  const response = await fetch('/api/v1/urls', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(request),
  });

  if (response.status === 429) {
    const retryHeader = response.headers.get('Retry-After');
    const retryAfter = retryHeader ? Math.max(1, Number.parseInt(retryHeader, 10) || 60) : 60;
    throw new RateLimitError(retryAfter, `Rate limit exceeded. Please wait ${retryAfter}s.`);
  }

  if (!response.ok) {
    let message = `Request failed with status ${response.status}`;
    try {
      const errBody = (await response.json()) as Partial<ApiErrorResponse>;
      if (errBody.message) {
        message = errBody.message;
      }
    } catch {
      // Fallback to generic message
    }
    throw new Error(message);
  }

  return (await response.json()) as ShortenResponse;
}

export async function getAnalytics(code: string): Promise<AnalyticsResponse> {
  const response = await fetch(`/api/v1/analytics/${encodeURIComponent(code)}`);
  if (!response.ok) {
    let message = `Failed to load analytics (${response.status})`;
    try {
      const errBody = (await response.json()) as Partial<ApiErrorResponse>;
      if (errBody.message) {
        message = errBody.message;
      }
    } catch {
      // Ignore
    }
    throw new Error(message);
  }
  return (await response.json()) as AnalyticsResponse;
}

export async function deleteShortUrl(code: string): Promise<void> {
  const response = await fetch(`/api/v1/urls/${encodeURIComponent(code)}`, {
    method: 'DELETE',
  });
  if (!response.ok && response.status !== 204) {
    throw new Error(`Failed to delete short URL (${response.status})`);
  }
}
