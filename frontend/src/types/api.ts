export interface ShortenRequest {
  longUrl: string;
  ttlDays: number | null;
  customAlias?: string | null;
  category?: string | null;
}

export interface UpdateUrlRequest {
  longUrl: string;
  ttlDays: number | null;
}

export interface ShortenResponse {
  code: string;
  shortUrl: string;
  originalUrl: string;
  createdAt: string;
  expiresAt: string | null;
  customAlias?: boolean;
  category?: string | null;
  totalClicks?: number;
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

export interface BreakdownItem {
  label: string;
  clicks: number;
}

export interface AnalyticsResponse {
  shortCode: string;
  totalClicks: number;
  dailyClicks: DailyClickStat[];
  recentActivity: RecentClick[];
  days?: number;
  qrScans?: number;
  byReferrer?: BreakdownItem[];
  byDevice?: BreakdownItem[];
  byCountry?: BreakdownItem[];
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

export type UserRole = 'USER' | 'ADMIN';

export interface UserProfile {
  id: string;
  email: string;
  displayName: string;
  role: UserRole;
}

export interface AuthResponse {
  accessToken: string;
  expiresInSeconds: number;
  user: UserProfile;
}

export interface PagedLinksResponse {
  items: ShortenResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface SystemMetricsResponse {
  urlsCreated: number;
  redirects: number;
  cacheHits: number;
  cacheMisses: number;
  cacheHitRatioPercent: number;
  rateLimitRejected: number;
  analyticsPublishFailures: number;
  postgresStatus: string;
  redisStatus: string;
}
