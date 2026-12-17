<div align="center">

![RapidURL Distributed Architecture](docs/assets/banner.svg)

# ⚡ RapidURL — Distributed URL Shortener Platform

**Horizontally scalable, fault-tolerant URL shortening, edge caching, distributed rate limiting, and async click analytics.**

[![Java 21](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/projects/jdk/21/)
[![Spring Boot 3.4](https://img.shields.io/badge/Spring_Boot-3.4.3-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![Redis 7](https://img.shields.io/badge/Redis-7-DC382D?style=for-the-badge&logo=redis&logoColor=white)](https://redis.io/)
[![Nginx](https://img.shields.io/badge/Nginx-1.27-009639?style=for-the-badge&logo=nginx&logoColor=white)](https://nginx.org/)
[![React 19](https://img.shields.io/badge/React-19_+_Vite-61DAFB?style=for-the-badge&logo=react&logoColor=black)](https://react.dev/)
[![Prometheus](https://img.shields.io/badge/Prometheus-Metrics-E6522C?style=for-the-badge&logo=prometheus&logoColor=white)](https://prometheus.io/)
[![Grafana](https://img.shields.io/badge/Grafana-Dashboards-F46800?style=for-the-badge&logo=grafana&logoColor=white)](https://grafana.com/)

</div>

---

> [!IMPORTANT]
> **Production Engineering Principles:** Stateless application tier, PostgreSQL as the source of truth, Redis as a resilient optimization/coordination layer (with automatic fallback), atomic Lua rate limiting, non-blocking Redis Streams analytics, and real measured k6 benchmarks.

---

## 🏗️ 1. System Architecture

```mermaid
flowchart LR
    classDef client fill:#0ea5e9,stroke:#0284c7,color:#fff,stroke-width:2px
    classDef edge fill:#10b981,stroke:#059669,color:#fff,stroke-width:2px
    classDef app fill:#6366f1,stroke:#4f46e5,color:#fff,stroke-width:2px
    classDef redis fill:#ef4444,stroke:#dc2626,color:#fff,stroke-width:2px
    classDef db fill:#3b82f6,stroke:#2563eb,color:#fff,stroke-width:2px
    classDef worker fill:#f59e0b,stroke:#d97706,color:#fff,stroke-width:2px
    classDef obs fill:#8b5cf6,stroke:#7c3aed,color:#fff,stroke-width:2px

    Client["🌐 Internet / Browser"]:::client --> Nginx["🛡️ Nginx Edge<br/>Static SPA + Round-Robin LB"]:::edge

    Nginx --> App1["☕ app-1<br/>Spring Boot"]:::app
    Nginx --> App2["☕ app-2<br/>Spring Boot"]:::app
    Nginx --> App3["☕ app-3<br/>Spring Boot"]:::app

    App1 & App2 & App3 --> Redis[("⚡ Redis 7<br/>Cache · Lua Rate Limit<br/>INCR IDs · Streams")]:::redis
    App1 & App2 & App3 --> Postgres[("🐘 PostgreSQL 16<br/>Source of Truth<br/>Flyway V1–V3")]:::db

    Redis -- "stream:clicks<br/>(Consumer Group)" --> Worker["⚙️ Analytics Worker<br/>Batch + DLQ + Retry"]:::worker
    Worker --> Postgres

    Prom["📊 Prometheus"]:::obs --> App1 & App2 & App3 & Worker
    Grafana["📈 Grafana"]:::obs --> Prom
```

### 🔄 Request & Cache-Aside Flow

```mermaid
sequenceDiagram
    autonumber
    actor User as 🌐 Client
    participant Nginx as 🛡️ Nginx Edge
    participant App as ☕ Spring Boot (1 of 3)
    participant Redis as ⚡ Redis 7
    participant PG as 🐘 PostgreSQL 16
    participant Worker as ⚙️ Analytics Worker

    User->>Nginx: GET /6LAze
    Nginx->>App: Proxy (Round-Robin + X-Forwarded-For)
    App->>Redis: Lua Sliding-Window Rate Limit Check
    Redis-->>App: Allowed (Remaining: 299)

    App->>Redis: GET url:v1:6LAze
    alt Cache Hit (Fast Path)
        Redis-->>App: "expiresAt|https://github.com/manikanta2834"
    else Cache Miss (Single-Flight Protected)
        App->>PG: SELECT * FROM url_mappings WHERE code = '6LAze'
        PG-->>App: Row (valid, not expired)
        App->>Redis: SETEX url:v1:6LAze (TTL = min(60m, expiry))
    end

    App--)Redis: Async XADD stream:clicks (salted ipHash)
    App-->>User: 302 Found (Location: https://github.com/manikanta2834)

    Note over Redis,Worker: Off the critical redirect path
    Worker->>Redis: XREADGROUP analytics-group (batch 100)
    Worker->>PG: Idempotent INSERT + daily_click_stats rollup
    Worker->>Redis: XACK
```

### 🗄️ Database Schema

```mermaid
erDiagram
    URL_MAPPINGS {
        bigint id PK
        varchar code UK "Unique B-tree Index (Base62)"
        varchar long_url
        timestamptz created_at
        timestamptz expires_at
    }
    CLICK_EVENTS {
        uuid event_id PK "Idempotency Key"
        varchar short_code
        timestamptz clicked_at
        varchar ip_hash "Salted SHA-256"
        varchar user_agent
        varchar referrer
    }
    DAILY_CLICK_STATS {
        varchar short_code PK
        date click_date PK
        bigint click_count
    }
    DEAD_LETTER_EVENTS {
        uuid event_id PK
        varchar stream_record_id
        text payload
        text error_message
        timestamptz failed_at
    }
```

---

## ✨ 2. Key Engineering Capabilities

| Layer | Implementation | Fault-Tolerance / Security |
|---|---|---|
| **Edge & Frontend** | React 19 + TypeScript + Vite (`93.99 KB` gzipped initial load), client-side SVG QR codes, lazy-loaded `/dashboard/:code` (`2.09 KB`), served statically by Nginx (`1y` immutable `/assets/`) | Strict `Content-Security-Policy`, `X-Frame-Options: DENY`, `nosniff`, `no-referrer` |
| **Load Balancing** | 3 stateless Spring Boot instances behind Nginx (`keepalive 64`, `proxy_next_upstream`) | Stopping `app-2` mid-traffic yields **0 dropped requests**; `/actuator/` blocked publicly |
| **ID Generation** | Atomic Redis Lua `INCR` with `100,000,000` offset + Base62 (`0-9a-zA-Z`) | Automatic fallback to PostgreSQL `url_id_seq` (`1,000,000,000+`) if Redis is down |
| **Caching** | Redis cache-aside with `min(cacheTtl, urlExpiry)` TTL, negative caching (`404`), per-key single-flight lock | Redis outages transparently fall back to PostgreSQL |
| **Rate Limiting** | Atomic Redis Lua sliding-window per `(routeGroup, clientIp)` (`429` + `Retry-After`) | CIDR-validated `X-Forwarded-For` parsing prevents IP spoofing |
| **Async Analytics** | Non-blocking Redis Streams (`XADD`), standalone `analytics-worker` (`XREADGROUP`, `XAUTOCLAIM`, batching, DLQ) | Redirects never block on analytics DB writes; raw IPs never stored |
| **Observability** | Micrometer counters/histograms, MDC `X-Request-Id` correlation IDs, Prometheus, Grafana | Pre-provisioned Grafana dashboard at `:3000` |

---

## 📊 3. Measured k6 Performance Benchmarks

All benchmarks were executed on the live 9-container Docker Compose stack (`12 CPUs`, `7.595 GiB RAM`, `100 VUs` for `30s` using [02-redirect-cache-hit.js](file:///c:/RapidURL/load-tests/02-redirect-cache-hit.js)). See [benchmark-report.md](file:///c:/RapidURL/performance/results/benchmark-report.md) for full details.

| Workload Mode | Total Requests | Throughput (RPS) | p50 Latency | p95 Latency | Error Rate |
|---|---:|---:|---:|---:|---:|
| **Baseline (No Cache, `TTL=0`)** | 17,385 | 569.76 /s | 123.15 ms | 490.47 ms | 7.08% |
| **Optimized (Redis Cache-Aside)** | **23,645** | **750.06 /s** (`+31.6%`) | **58.64 ms** (`2.1× faster`) | **264.35 ms** (`1.85× faster`) | **0.00%** |

---

## 🚀 4. Quick Start

1. **Configure environment variables:**
   ```powershell
   Copy-Item .env.example .env
   # Edit .env and set POSTGRES_PASSWORD
   ```

2. **Start the entire 9-container platform:**
   ```powershell
   docker compose up -d --build
   ```

3. **Open the live services:**
   - **Web UI (Shortener + QR Code):** http://localhost:8080/
   - **Analytics Dashboard:** http://localhost:8080/dashboard
   - **Grafana Dashboard:** http://localhost:3000/ (`admin` / `admin`)
   - **Prometheus Targets:** http://localhost:9090/targets

---

## 🧪 5. Testing & Verification

```powershell
# Backend unit & WebMvc tests
.\mvnw.cmd test

# Independent analytics-worker tests
.\mvnw.cmd -f analytics-worker/pom.xml test

# Frontend unit/component tests & < 100 KB gzipped bundle check
cd frontend
npm test
npm run build:check
```

### Live Smoke Test (PowerShell)
```powershell
$res = Invoke-RestMethod -Uri "http://localhost:8080/api/v1/urls" `
  -Method Post -ContentType "application/json" `
  -Body '{"longUrl":"https://github.com/manikanta2834","ttlDays":7}'

curl.exe -i "http://localhost:8080/$($res.code)"
Start-Sleep -Seconds 2
Invoke-RestMethod -Uri "http://localhost:8080/api/v1/analytics/$($res.code)"
```

---

## 📚 6. Deep-Dive Documentation

- [Architecture & Request Flows](docs/architecture.md)
- [Database Schema & Indexing](docs/database-design.md)
- [API Contracts](docs/api-design.md)
- [Engineering Decisions & Trade-Offs](docs/engineering-decisions.md)
- [Performance Benchmark Report](performance/results/benchmark-report.md)
