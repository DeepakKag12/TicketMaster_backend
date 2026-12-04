# ShowPass — Project State

- **Current Phase:** Phase 2 — Seat Map, Holds, Concurrency & Live Sync (**COMPLETE** — Verified `20/20` unit + `10/10` Testcontainers ITs + `4/4` Playwright E2E)
- **Backend Branch:** `phase-2-seatmap`
- **Frontend Branch:** `phase-2-seatmap`

## Done Features
- **Phase 1 (`phase-1-complete`):** Env validation, Flyway `V1__core_schema.sql`, Argon2/JWT auth + rotating refresh cookies + RBAC, Indian catalog seed (`10` cities, `16` venues, `26` attractions, `72` events, `144` showtimes, `21,726` `show_seats`), discovery, FTS + `pg_trgm` typo search, Redis read-through cache, favorites, BookMyShow-style frontend shell.
- **Phase 2 Backend (`phase-2-seatmap`):**
  - RE + Design docs: `re/{seat-map,seat-selection,seat-hold,concurrency-engine,realtime-availability}.md` and `design/{seat-map,seat-selection,seat-hold,concurrency-engine,realtime-availability}.md`.
  - Updated `erd.md`, `openapi.yaml` (+ regenerated `api-types.generated.ts`), `INTERFACES.md`, `DECISIONS.md` (`ADR-013`–`ADR-016`), `perf.md`.
  - Flyway `V2__holds.sql` (`showtimes.availability_version`, `showtime_ga_inventory`, `seat_holds`, `hold_items`, `realtime_outbox`, `notification_outbox`) + `CatalogSeeder` GA backfill.
  - Layer-1 `RedisSeatLockManager` (atomic Lua batch lock/release, rollback compensation, fail-open) + Layer-2 `PostgresSeatInventoryAdapter` (CAS `UPDATE`, `FOR UPDATE SKIP LOCKED`, GA atomic counter).
  - `SeatSelectionStrategy` (`ManualSelectionStrategy`, `BestAvailableStrategy`, `GeneralAdmissionStrategy`) + `AcquireHoldUseCase` (`Idempotency-Key`), `GetHoldUseCase`, `ReleaseHoldUseCase`, `ExpireHoldsUseCase`.
  - JobRunr recurring sweeper (`ExpiredHoldCleanupJob`, every 15s) + `RealtimeOutboxDispatcher` (`150ms` batch) -> `RedisRealtimePublisher` (`seat-events`) -> STOMP `/ws` (`/topic/showtimes/{showtimeId}/seats`).
  - `SeatSelectionStrategiesTest` (4/4), `SeatHoldConcurrencyIT` (60-thread same-seat race with/without Redis flush, GA oversell guard, idempotency, JobRunr expiry, two-STOMP-client sync), k6 script `tests/load/seat-contention.js`.
- **Phase 2 Frontend (`phase-2-seatmap`):**
  - `/showtimes/:showtimeId/seats` (`ShowtimeSeatsPage`, `SeatCanvasSvg` with zoom/pan/pinch & >1,200-seat virtualization + arrow-key ARIA nav, `SeatTraySidebar` with Manual/Best Available/GA Zones, `HoldCountdownBanner` with final-minute pulse, `ExpiredHoldModal`, `@stomp/stompjs` `useSeatRealtime` + 5s polling fallback).
  - Vitest tests (`SeatCanvasSvg.test.tsx`, `HoldCountdownBanner.test.tsx`) + Playwright E2E `e2e/phase2.spec.ts`.

## In-Progress Item
- None (Phase 2 complete and tagged `phase-2-complete`).

## Exact Next 3 Steps
1. Create branch `phase-3-demand` in both repos.
2. Complete Phase 3 RE + Design docs (`waiting-room`, `anti-scalping`, `pricing-fees`, `promo-codes`), `erd.md`, `openapi.yaml` (+ `npm run api:types`).
3. Implement `V3__pricing_fees_promos.sql`, Redis ZSET waiting room + batch admitter, `@RateLimit` AOP + limits, pricing/fee/promo engines, k6 surge test, and frontend `/showtimes/:showtimeId/queue` + pricing sidebar.

## Redis Keys & WebSocket Topics (Phase 2)
| Key / Topic / Channel | Purpose | TTL / Cadence |
| :--- | :--- | :--- |
| `seat:lock:{showtimeId}:{seatId}` | Layer-1 Lua batch seat lock (`{userId}:{holdToken}`) | `SEAT_LOCK_TTL_SECONDS` (600s) |
| Redis Pub/Sub `seat-events` | Cross-instance `SeatDeltaBatch` broadcast | Real-time (`150ms` outbox batch) |
| STOMP `/ws` -> `/topic/showtimes/{showtimeId}/seats` | Live seat & GA delta stream (versions monotonic) | `150ms` batched deltas |

## Open Questions / Blockers
- None.
