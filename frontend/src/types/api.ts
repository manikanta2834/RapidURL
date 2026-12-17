export interface ShortenRequest {
  longUrl: string;
  ttlDays: number | null;
}

export interface ShortenResponse {
  code: string;
  shortUrl: string;
  originalUrl: string;
  createdAt: string;
  expiresAt: string | null;
}

export interface ApiErrorResponse {
  timestamp: string;
  status: number;
  error: string;
  message: string;
  path: string;
  correlationId?: string;
}

export interface DailyClickStat {
  date: string;
  clicks: number;
}

export interface RecentClick {
  eventId: string;
  timestamp: string;
  referrer: string;
  userAgent: string;
}

export interface AnalyticsResponse {
  shortCode: string;
  totalClicks: number;
  dailyClicks: DailyClickStat[];
  recentActivity: RecentClick[];
}
