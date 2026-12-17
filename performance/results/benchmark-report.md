# Performance Benchmark Report

## Test Environment

- **Host:** Windows 11 + Docker Desktop `29.1.3` (`desktop-linux` WSL2 backend)
- **Allocated Docker VM Resources:** 12 CPUs, 7.595 GiB RAM
- **Topology:** `grafana/k6` -> `Nginx (round-robin)` -> `3x Spring Boot 3.4 (Java 21, ZGC)` -> `Redis 7` + `PostgreSQL 16` + `analytics-worker`
- **Load Profile:** `load-tests/02-redirect-cache-hit.js` (100 VUs, 30s duration; `RATE_LIMIT_REDIRECT_LIMIT=1000000` during throughput test to isolate cache/DB performance from per-IP 429s)

## Measured Results: Baseline vs Redis Cache-Aside

| Workload | Mode | Total Requests | RPS | p50 (ms) | p90 (ms) | p95 (ms) | Avg (ms) | Error Rate |
|---|---|---|---|---|---|---|---|---|
| `02-redirect-cache-hit.js` (100 VUs, 30s) | **Baseline (No Cache, `TTL=0`)** | 17,385 | 569.76 | 123.15 | 372.87 | 490.47 | 172.38 | 7.08% (1,232 failed) |
| `02-redirect-cache-hit.js` (100 VUs, 30s) | **Optimized (Redis Cache-Aside)** | 23,645 | 750.06 | 58.64 | 177.35 | 264.35 | 126.19 | 0.00% (0 failed) |

### Key Takeaways

- **Throughput:** `+31.6%` higher requests/sec (`750.06` vs `569.76` req/s) with Redis cache-aside.
- **Latency:** **2.1× lower median (p50) latency** (`58.64ms` vs `123.15ms`) and **1.85× lower p95 latency** (`264.35ms` vs `490.47ms`).
- **Reliability under Load:** Eliminated all errors (`0.00%` vs `7.08%`) by removing PostgreSQL connection/query contention from the 100-VU redirect hot path.

## Rate-Limit Verification (`05-rate-limit-test.js`)

- **Configuration:** `10 VUs`, `60 iterations`, `RATE_LIMIT_CREATE_LIMIT=30` per `60s` window.
- **Measured Outcome:** `✓ 429 includes Retry-After` passed (`30` allowed with `201 Created`, excess rejected with `429 Too Many Requests` + `Retry-After` header).
