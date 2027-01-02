import type {
  AliasSuggestionResponse,
  AnalyticsInsightResponse,
  AnalyticsResponse,
  ApiErrorResponse,
  PagedLinksResponse,
  ShortenRequest,
  ShortenResponse,
  SystemMetricsResponse,
  UpdateUrlRequest,
  WebhookResponse,
} from '../types/api';
import { authorizedFetch } from './authApi';

export class RateLimitError extends Error {
  readonly retryAfterSeconds: number;

  constructor(retryAfterSeconds: number, message: string) {
    super(message);
    this.name = 'RateLimitError';
    this.retryAfterSeconds = retryAfterSeconds;
  }
}

export async function shortenUrl(request: ShortenRequest): Promise<ShortenResponse> {
  const response = await authorizedFetch('/api/v1/urls', {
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

export async function getMyLinks(page = 0, size = 20): Promise<PagedLinksResponse> {
  const response = await authorizedFetch(`/api/v1/urls/me?page=${page}&size=${size}`);
  if (!response.ok) {
    throw new Error(`Failed to load your links (${response.status})`);
  }
  return (await response.json()) as PagedLinksResponse;
}

export async function getSystemMetrics(): Promise<SystemMetricsResponse> {
  const response = await authorizedFetch('/api/v1/admin/system-metrics');
  if (!response.ok) {
    throw new Error(`Failed to load system metrics (${response.status})`);
  }
  return (await response.json()) as SystemMetricsResponse;
}

export async function getAnalytics(code: string, days: 7 | 30 = 30): Promise<AnalyticsResponse> {
  const query = days === 7 ? '?days=7' : '';
  const response = await authorizedFetch(`/api/v1/analytics/${encodeURIComponent(code)}${query}`);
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

export async function updateShortUrl(
  code: string,
  request: UpdateUrlRequest
): Promise<ShortenResponse> {
  const response = await authorizedFetch(`/api/v1/urls/${encodeURIComponent(code)}`, {
    method: 'PATCH',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(request),
  });
  if (!response.ok) {
    let message = `Failed to update short URL (${response.status})`;
    try {
      const errBody = (await response.json()) as Partial<ApiErrorResponse>;
      if (errBody.message) {
        message = errBody.message;
      }
    } catch {
      // Fallback to status message
    }
    throw new Error(message);
  }
  return (await response.json()) as ShortenResponse;
}

export async function deleteShortUrl(code: string): Promise<void> {
  const response = await authorizedFetch(`/api/v1/urls/${encodeURIComponent(code)}`, {
    method: 'DELETE',
  });
  if (!response.ok && response.status !== 204) {
    throw new Error(`Failed to delete short URL (${response.status})`);
  }
}

export async function suggestAliases(longUrl: string): Promise<AliasSuggestionResponse> {
  const response = await authorizedFetch('/api/v1/ai/suggest-alias', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ longUrl }),
  });
  if (response.status === 401) {
    throw new Error('Please sign in to use AI alias suggestions.');
  }
  if (!response.ok) {
    throw new Error(`Failed to suggest aliases (${response.status})`);
  }
  return (await response.json()) as AliasSuggestionResponse;
}

export async function getAnalyticsInsights(code: string): Promise<AnalyticsInsightResponse> {
  const response = await authorizedFetch(`/api/v1/analytics/${encodeURIComponent(code)}/insights`);
  if (!response.ok) {
    throw new Error(`Failed to load insights (${response.status})`);
  }
  return (await response.json()) as AnalyticsInsightResponse;
}

export async function saveWebhook(
  code: string,
  webhookUrl: string,
  thresholdClicks: number
): Promise<WebhookResponse> {
  const response = await authorizedFetch(`/api/v1/urls/${encodeURIComponent(code)}/webhook`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ webhookUrl, thresholdClicks }),
  });
  if (!response.ok) {
    let message = `Failed to save webhook (${response.status})`;
    try {
      const errBody = (await response.json()) as Partial<ApiErrorResponse>;
      if (errBody.message) message = errBody.message;
    } catch {
      // Ignore
    }
    throw new Error(message);
  }
  return (await response.json()) as WebhookResponse;
}
