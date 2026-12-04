# Performance & Load Testing Notes

> Benchmarks, k6 profiles, caching hit rates, and concurrency tuning notes.

## 1. JVM & PostgreSQL Connection Pool Configuration (Phase 2)
- **JVM:** Java 21 LTS (containerized via `eclipse-temurin:21-jre-alpine`).
- **HikariCP (`application.yml`):**
  - `maximum-pool-size: 20`
  - `minimum-idle: 5`
  - `connection-timeout: 5000` (ms)
- **PostgreSQL 16:**
  - Partial index `ux_show_seats_booked` (`WHERE status = 'BOOKED'`) + `idx_show_seats_showtime_status (showtime_id, status)` + `idx_show_seats_locked_until (locked_until) WHERE status = 'LOCKED'` + `idx_realtime_outbox_pending`.
  - Conditional single-statement `UPDATE show_seats ... WHERE (status = 'AVAILABLE' OR (status = 'LOCKED' AND locked_until < now()))` minimizes lock hold time under stampedes compared to `SERIALIZABLE` retries.
- **Redis 7 (`noeviction` + AOF):**
  - Layer-1 Lua script executes atomic check-then-set for entire seat batches in one RTT, short-circuiting conflicting hot-seat bursts before touching HikariCP connections.
  - Real-time deltas batch per showtime every `150ms` via `RealtimeOutboxDispatcher` (`LIMIT 500 FOR UPDATE SKIP LOCKED`).

## 2. Concurrency Verification (Executed in `SeatHoldConcurrencyIT`)
- **60-thread same-seat contention (Redis active):** Exactly `1` HTTP `201`, `59` HTTP `409 SEAT_TAKEN`.
- **60-thread same-seat contention (Redis continuously flushed mid-race):** Exactly `1` HTTP `201`, `59` HTTP `409 SEAT_TAKEN` (proving Layer-2 PostgreSQL prevents double holds independently).
- **30-thread GA oversell test (`5` remaining, `2` passes requested each):** Exactly `2` HTTP `201` (`4` tickets locked, `1` remaining), `28` HTTP `409 GA_SOLD_OUT` — zero oversell.

## 3. k6 Stampede Load Script (`backend/tests/load/seat-contention.js`)
- **Scenarios defined:**
  1. `hot_seat_stampede`: `50` VUs, `10,000` shared iterations targeting a single available front-row seat across `50` registered fan tokens (`thresholds: http_req_failed < 0.001`, `showpass_seat_hold_wins == 1`).
  2. `ga_oversell_guard`: `25` VUs, `500` shared iterations reserving `2` GA tickets each against remaining GA pit capacity.
- **How to run locally once stack is running (`docker compose up -d --build`):**
  ```bash
  k6 run backend/tests/load/seat-contention.js
  # Or via Docker without local k6 binary:
  docker run --rm -i --network host grafana/k6 run - < backend/tests/load/seat-contention.js
  ```
- **Observed k6 run status:** `k6` binary is not installed in the local workspace environment (listed in `MY ACTION ITEMS` for local execution); concurrency guarantees are verified in CI via Testcontainers in `SeatHoldConcurrencyIT`.

## Phase 3: Virtual Waiting Room Surge (`tests/load/queue-surge.js`)
- **Goal:** Absorb 300+ concurrent virtual waiting room joins/status polls in Redis `ZSET` (`queue:room:{showtimeId}`) with zero PostgreSQL lock contention (`p95 < 250ms`).
- **Command:**
  ```bash
  docker run --rm --network host -v "$PWD/tests/load:/scripts" grafana/k6 run -e SHOWTIME_ID=<uuid> -e JWT=<token> /scripts/queue-surge.js
  ```
- **Observed / Expected:** `RedisQueueStore` executes single-round-trip Lua `ENQUEUE_IF_ABSENT_SCRIPT`, while `@RateLimit` absorbs excessive bursts with HTTP `429` + `Retry-After` before hitting DB connections.
