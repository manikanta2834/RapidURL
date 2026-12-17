# System Architecture

## 1. High-Level Topology

```mermaid
flowchart TD
    Client["Internet / API Client"] --> Nginx["Nginx Load Balancer (Round-Robin + Health Checks)"]

    Nginx --> App1["App Instance 1 (Stateless Spring Boot)"]
    Nginx --> App2["App Instance 2 (Stateless Spring Boot)"]
    Nginx --> App3["App Instance 3 (Stateless Spring Boot)"]

    App1 --> Redis["Redis 7 (Cache + Rate Limit + ID Sequence + Streams)"]
    App2 --> Redis
    App3 --> Redis

    App1 --> Postgres["PostgreSQL 16 (Source of Truth)"]
    App2 --> Postgres
    App3 --> Postgres

    Redis -- "Redis Streams (stream:clicks)" --> Worker["Analytics Worker (Consumer Group)"]
    Worker --> Postgres

    Prom["Prometheus"] --> App1
    Prom --> App2
    Prom --> App3
    Prom --> Worker
    Grafana["Grafana"] --> Prom
```

## 2. Core Design Principles

1. **Stateless Application Tier:** All three Spring Boot instances (`app-1`, `app-2`, `app-3`) share no local in-memory state required for correctness. Any instance can serve any `POST` or `GET` request.
2. **PostgreSQL as Source of Truth:** Every shortened URL and aggregated click event is durably persisted in PostgreSQL. Redis is an optimization and coordination layer, never the sole source of truth.
3. **Cache-Aside Read Path:** Redirects (`GET /{code}`) check Redis first. On a cache miss, the service queries PostgreSQL, validates expiration, populates Redis with `min(cacheTtl, urlRemainingTtl)`, and returns HTTP `302`.
4. **Non-Blocking Analytics:** Redirects publish a lightweight click event to Redis Streams (`XADD`) and immediately return HTTP `302`. The independent `analytics-worker` consumes events in batches via a consumer group (`XREADGROUP`) and persists them idempotently to PostgreSQL.
5. **Graceful Degradation:**
   - **Redis down (Reads):** Redirects catch Redis exceptions and fall back to PostgreSQL.
   - **Redis down (ID generation):** Falls back to a dedicated PostgreSQL `SEQUENCE` (`url_id_seq`) or configured range allocator so URL creation remains available without collisions.
   - **Redis down (Rate limiting):** Fails open with warning metrics/logs so legitimate traffic is not blackholed.
   - **App instance down:** Nginx `proxy_next_upstream` and passive health checks route traffic to the remaining healthy instances.
   - **Analytics worker down:** Events buffer safely in Redis Streams and are processed (including pending-message recovery via `XAUTOCLAIM`) when the worker restarts.

## 3. Request Flows

### 3.1 URL Creation (`POST /api/v1/urls`)
1. Nginx forwards request with `X-Forwarded-For` / `X-Real-IP`.
2. `CorrelationIdFilter` attaches `X-Request-Id` to MDC logs.
3. `RateLimitFilter` resolves trusted client IP and executes an atomic Lua sliding-window check in Redis.
4. `UrlValidationService` validates scheme (`http`/`https`), host, and length (`<= 2048`).
5. `IdGenerator` allocates a globally unique `long` ID (Redis `INCR` with offset, or PostgreSQL `SEQUENCE` fallback) and `Base62Encoder` encodes it.
6. `UrlMappingRepository` persists the mapping in PostgreSQL.
7. Returns `201 Created` with short URL metadata.

### 3.2 URL Redirect (`GET /{code}`)
1. `RateLimitFilter` enforces read-path rate limit.
2. `UrlCacheService` checks `url:v1:{code}` and `url:neg:v1:{code}` in Redis.
3. On hit: validate cached payload, publish async click event to `stream:clicks`, return `302 Found`.
4. On miss: acquire short per-key single-flight guard (stampede protection), query PostgreSQL, validate expiration (`404` if missing, `410` if expired), populate Redis with bounded TTL (or short negative-cache TTL for `404`), publish click event, return `302 Found`.

## 4. Redis Key Structure

| Key Pattern | Type | Purpose | TTL |
|---|---|---|---|
| `seq:url:id` | String (Integer) | Atomic distributed ID counter (`INCR`, initialized at offset `100000000`) | Persistent |
| `url:v1:{code}` | String (JSON/Pipe) | Cached `{longUrl, expiresAtEpochMs}` | `min(app.cache-ttl, remainingUrlTtl)` |
| `url:neg:v1:{code}` | String (`"1"`) | Negative cache for non-existent short codes | `60s` (configurable) |
| `rl:{group}:{ip}` | ZSET / String | Atomic sliding-window rate-limit state | Window duration |
| `stream:clicks` | Stream | Click analytics event stream | Bounded (`MAXLEN ~`) |
| `stream:clicks:dlq` | Stream | Dead-letter stream for unprocessable events | Bounded (`MAXLEN ~`) |

## 5. Scalability Bottlenecks & Mitigations

- **Hot Keys on Viral URLs:** Cache-aside in Redis absorbs read spikes; single-flight guard on cache miss prevents thundering herd to PostgreSQL.
- **Database Write Contention on Analytics:** Direct per-click `INSERT`s are avoided; `analytics-worker` batches inserts (`INSERT ... ON CONFLICT DO NOTHING`) and updates daily rollups.
- **Redis Single Point of Failure:** Application degrades to PostgreSQL for reads and PostgreSQL `SEQUENCE` for IDs; Redis AOF persistence (`appendonly yes`) preserves stream and counter durability across restarts.
