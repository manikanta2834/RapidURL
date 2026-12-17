# Engineering Decisions & Trade-Offs

## 1. Distributed Unique ID Generation

We wrap ID allocation behind an `IdGenerator` interface (`long nextId()`) so the strategy can evolve without touching `UrlShortenerService` or `Base62Encoder`.

| Strategy | Pros | Cons | Verdict |
|---|---|---|---|
| **1. DB Auto-Increment (`IDENTITY`/`SERIAL`)** | Zero extra infra; strictly unique. | Single DB write bottleneck; requires 2 round-trips (insert to get ID, update code) or DB-specific `RETURNING`; leaks total URL count. | **Rejected as primary** (kept only as a PostgreSQL `SEQUENCE` fallback). |
| **2. Redis `INCR` (with offset)** | Sub-millisecond atomic increments across all app instances; 1 DB write per create; simple to reason about. | Depends on Redis availability and persistence (AOF). | **Selected (Primary)** with `100,000,000` offset + PostgreSQL `SEQUENCE` fallback on Redis failure. |
| **3. Pre-allocated ID Ranges** | Zero network calls per ID; high throughput; survives brief Redis/DB blips. | Wastes unused range on instance crash/restart; slightly more coordination logic. | **Documented upgrade path** via `IdGenerator` interface. |
| **4. Snowflake-style 64-bit IDs** | Decentralized, time-sortable, no central coordinator after worker-ID assignment. | Requires 10–11 char Base62 codes (64-bit numbers); requires ZooKeeper/env worker-ID management and clock-skew handling. | **Overkill for initial scale**, supported by `IdGenerator` abstraction. |

### Encoding: Base62
- Alphabet: `0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ` (62 characters).
- 7 characters = $62^7 \approx 3.52 \times 10^{12}$ unique URLs.
- Starting at offset `100,000,000` produces 5+ character codes immediately (e.g., `6LAze`) instead of `1`, `2`, `3`.

## 2. Caching Strategy: Cache-Aside vs Write-Through
- **Decision:** Cache-aside on `GET /{code}` rather than write-through on `POST /api/v1/urls`.
- **Rationale:** Many shortened URLs are never clicked or clicked only long after creation. Cache-aside keeps Redis memory focused on the hot working set, caps Redis TTL at `min(configuredTtl, urlRemainingTtl)`, and uses short-TTL negative caching (`url:neg:v1:{code}`) to protect PostgreSQL from 404 floods.

## 3. Asynchronous Analytics: Redis Streams vs Kafka/RabbitMQ
- **Decision:** Redis Streams (`XADD` + `XREADGROUP` + `XAUTOCLAIM`).
- **Rationale:** Redis is already in the stack for caching and rate limiting. Redis Streams provides consumer groups, at-least-once delivery, pending-entry recovery, and natural backpressure without introducing a separate Kafka/ZooKeeper/RabbitMQ cluster.

## 4. Rate Limiting: Atomic Lua Sliding Window
- **Decision:** Redis Lua script implementing a sliding-window counter per `(routeGroup, trustedClientIp)`.
- **Rationale:** Single-RTT atomic execution in Redis prevents race conditions (`GET` then `INCR` bugs) across `app-1`, `app-2`, and `app-3`. `ClientIpResolver` only trusts `X-Forwarded-For` when `remoteAddr` belongs to configured `TRUSTED_PROXY_CIDRS` (e.g., Nginx container subnet).
