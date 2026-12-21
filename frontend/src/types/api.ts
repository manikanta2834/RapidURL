export interface ShortenRequest {
  longUrl: string;
  ttlDays: number | null;
  customAlias?: string | null;
  category?: string | null;
}

export interface ShortenResponse {
  code: string;
  shortUrl: string;
  originalUrl: string;
  createdAt: string;
  expiresAt: string | null;
  customAlias?: boolean;
  category?: string | null;
}

export interface AliasSuggestionResponse {
  suggestions: string[];
  category: string;
  aiGenerated: boolean;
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

export interface AnalyticsInsightResponse {
  shortCode: string;
  summary: string;
  aiGenerated: boolean;
}

export interface WebhookResponse {
  shortCode: string;
  webhookUrl: string;
  thresholdClicks: number;
  triggeredAt: string | null;
}
