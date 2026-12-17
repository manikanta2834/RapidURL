# Database Design (PostgreSQL 16+)

All schema changes are managed via **Flyway** migrations in `src/main/resources/db/migration/`. Hibernate `ddl-auto` is set to `validate` in production/Docker profiles.

## 1. Entity-Relationship Overview

```mermaid
erDiagram
    URL_MAPPINGS {
        bigint id PK
        varchar(16) code UK
        varchar(2048) long_url
        timestamptz created_at
        timestamptz expires_at
    }

    CLICK_EVENTS {
        uuid event_id PK
        varchar(16) short_code
        timestamptz clicked_at
        varchar(64) ip_hash
        varchar(512) user_agent
        varchar(2048) referrer
    }

    DAILY_CLICK_STATS {
        varchar(16) short_code PK
        date click_date PK
        bigint click_count
    }

    DEAD_LETTER_EVENTS {
        uuid event_id PK
        text payload
        text error_message
        timestamptz failed_at
    }
```

## 2. Tables & Indexes

### 2.1 `url_mappings` (`V1__create_url_mappings.sql`)
- `id BIGINT PRIMARY KEY` — Allocated by `IdGenerator` (not `SERIAL`/`IDENTITY`, so the application controls globally unique IDs cleanly).
- `code VARCHAR(16) NOT NULL` — Base62-encoded short code.
- `long_url VARCHAR(2048) NOT NULL` — Destination URL (`http` or `https`).
- `created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()`
- `expires_at TIMESTAMPTZ NULL`
- **Constraints & Indexes:**
  - `CONSTRAINT uq_url_mappings_code UNIQUE (code)` — Automatically creates a B-tree unique index on `code` for $O(\log N)$ lookup on cache misses and guarantees uniqueness at the storage layer.
  - `CREATE INDEX idx_url_mappings_expires_at ON url_mappings (expires_at) WHERE expires_at IS NOT NULL` — Partial index to support efficient expired-URL cleanup jobs without bloating the index for non-expiring URLs.

### 2.2 `url_id_seq` (`V2__url_id_sequence.sql`)
- `CREATE SEQUENCE IF NOT EXISTS url_id_seq START WITH 1000000000 INCREMENT BY 1`
- Used as a collision-free fallback ID allocator when Redis is unavailable. Starting at `1,000,000,000` ensures fallback IDs do not collide with the Redis primary range (`100,000,000`..`999,999,999`) for standard workloads, and `uq_url_mappings_code` enforces final uniqueness.

### 2.3 `click_events`, `daily_click_stats`, `dead_letter_events` (`V3__create_click_analytics.sql`)
- `click_events`:
  - `event_id UUID PRIMARY KEY` — Enables idempotent ingestion via `INSERT INTO click_events (...) VALUES (...) ON CONFLICT (event_id) DO NOTHING`.
  - `INDEX idx_click_events_code_time ON click_events (short_code, clicked_at DESC)` — Fast retrieval of recent activity per short code.
- `daily_click_stats`:
  - Composite PK `(short_code, click_date)` — Updated via `INSERT ... ON CONFLICT (short_code, click_date) DO UPDATE SET click_count = daily_click_stats.click_count + EXCLUDED.click_count` for fast `O(1)`/`O(days)` analytics queries without scanning raw `click_events`.
- `dead_letter_events`:
  - Stores events that exceeded retry thresholds in `analytics-worker` for inspection and replay.

## 3. Why Index `code`?
Reads (`GET /{code}`) outnumber writes by 10:1 to 100:1. Without a unique index on `code`, every cache miss would trigger a sequential table scan ($O(N)$). A B-tree unique index makes lookups $O(\log N)$ while simultaneously enforcing global uniqueness across concurrent instances.
