# API Design

OpenAPI 3.0 interactive documentation is exposed via `springdoc-openapi` at `/swagger-ui.html` and `/v3/api-docs` (enabled in dev/local profiles).

## 1. Endpoints

### 1.1 Create Short URL
- **Endpoint:** `POST /api/v1/urls`
- **Request Body:**
```json
{
  "longUrl": "https://example.com/very/long/path",
  "ttlDays": 7
}
```
  - `longUrl` (required): Valid `http` or `https` URL, max 2048 characters.
  - `ttlDays` (optional): Positive integer (`1` to `3650`). Null means no expiration.
- **Response (`201 Created`):**
```json
{
  "code": "6LAze",
  "shortUrl": "http://localhost:8080/6LAze",
  "originalUrl": "https://example.com/very/long/path",
  "createdAt": "2026-12-18T00:00:00Z",
  "expiresAt": "2026-12-25T00:00:00Z"
}
```

### 1.2 Redirect to Original URL
- **Endpoint:** `GET /{code}`
- **Responses:**
  - `302 Found` with `Location: <originalUrl>` and `Cache-Control: no-store` (so browser caching doesn't bypass analytics or expiration).
  - `404 Not Found` if `code` does not exist.
  - `410 Gone` if `code` exists but `expiresAt` is in the past.
  - `429 Too Many Requests` with `Retry-After` header if rate limit exceeded.

### 1.3 Delete Short URL (Cache Invalidation)
- **Endpoint:** `DELETE /api/v1/urls/{code}`
- **Responses:**
  - `204 No Content` — Deletes mapping from PostgreSQL and evicts `url:v1:{code}` from Redis.
  - `404 Not Found` — If `code` does not exist.

### 1.4 Get Click Analytics
- **Endpoint:** `GET /api/v1/analytics/{code}`
- **Response (`200 OK`):**
```json
{
  "shortCode": "6LAze",
  "totalClicks": 142,
  "dailyClicks": [
    { "date": "2026-12-18", "clicks": 142 }
  ],
  "recentActivity": [
    {
      "eventId": "550e8400-e29b-41d4-a716-446655440000",
      "timestamp": "2026-12-18T00:05:12Z",
      "referrer": "https://github.com/",
      "userAgent": "Mozilla/5.0..."
    }
  ]
}
```

## 2. Standard Error Response
All errors return a consistent JSON structure without stack traces or internal details:
```json
{
  "timestamp": "2026-12-18T00:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "URL must use http or https scheme",
  "path": "/api/v1/urls",
  "correlationId": "a1b2c3d4"
}
```
