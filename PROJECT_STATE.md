# ShowPass — Project State

- **Current Phase:** Phase 3 — Waiting Room, Anti-Scalping, Pricing, Fees & Promos (**COMPLETE** — Verified `24/24` unit + `11/11` Testcontainers ITs + `5/5` Playwright E2E)
- **Backend Branch:** `phase-3-demand`
- **Frontend Branch:** `phase-3-demand`

## Done Features
- **Phase 1 (`phase-1-complete`):** Env validation, Flyway `V1__core_schema.sql`, Argon2/JWT auth + rotating refresh cookies + RBAC, Indian catalog seed (`10` cities, `16` venues, `26` attractions, `72` events, `144` showtimes, `21,726` `show_seats`), discovery, FTS + `pg_trgm` typo search, Redis read-through cache, favorites, BookMyShow-style frontend shell.
- **Phase 2 (`phase-2-complete`):** Interactive SVG seat map, dual-layer Redis Lua + Postgres CAS/SKIP LOCKED/GA holds, JobRunr hold expiry, `150ms` transactional outbox + Redis Pub/Sub -> STOMP live sync.
- **Phase 3 Backend (`phase-3-demand`):**
  - RE + Design docs: `re/{waiting-room,anti-scalping,pricing-fees,promo-codes}.md` and `design/{...}.md`.
  - Updated `erd.md`, `openapi.yaml` (+ regenerated `api-types.generated.ts`), `INTERFACES.md`, `DECISIONS.md` (`ADR-017`–`ADR-019`), `perf.md`.
  - Flyway `V3__pricing_fees_promos.sql` (`fee_schedules`, `promo_codes`, `promo_redemptions`, `seat_holds` quote columns) + seeded 4 promos (`WELCOME10`, `EARLYBIRD`, `SHOWPASS500`, `EXPIRED20`).
  - `RedisQueueStore` (ZSET + atomic Lua enqueue + TTL admission keys) + `WaitingRoomAdmitterJob` + `HmacQueueTokenSigner` (`X-Queue-Admission-Token`) + STOMP `/topic/queue/{showtimeId}`.
  - `@RateLimit` AOP (`RateLimitAspect` + `RedisRateLimiter` + `429 Retry-After`) + DB-backed per-event ticket limits + `X-Device-Fingerprint`.
  - Composable `PricingStrategy` (`BaseTierPricingStrategy`, `DemandSurgePricingStrategy`), `FeeCalculator` (convenience, facility, processing, 18% GST), `DiscountStrategy` (`PercentageDiscountStrategy`, `FlatAmountDiscountStrategy`), `QuotePriceUseCase`, `ApplyHoldPromoUseCase`.
  - `PricingAndPromoUnitTest` (4/4), `WaitingRoomAndPricingIT` (high-demand queue gate, batch admission, fees/GST, promos, 429 rate-limit), k6 `tests/load/queue-surge.js`.
- **Phase 3 Frontend (`phase-3-demand`):**
  - `/showtimes/:showtimeId/queue` (`WaitingRoomPage` with STOMP + polling fallback + demo admit), high-demand gate in `ShowtimeSeatsPage`, `PricingBreakdownPanel` with pre-hold quotes & post-hold promo apply/remove.
  - `PricingBreakdownPanel.test.tsx` (2/2) + Playwright `e2e/phase3.spec.ts`.

## In-Progress Item
- None (Phase 3 complete and tagged `phase-3-complete`).

## Exact Next 3 Steps
1. Create branch `phase-4-orders` in both repos.
2. Write Phase 4 RE + Design docs (`checkout`, `payments`, `notifications`, `tickets-qr`, `refunds-event-status`, `transfer`, `resale`, `my-orders`), `erd.md`, `openapi.yaml` (+ `npm run api:types`).
3. Implement `V4__orders_tickets_resale.sql`, idempotent checkout, `PaymentGateway` (`Mock` + `Stripe`), JobRunr notification outbox, OpenPDF + rotating QR tickets, refunds, transfers, resale, and frontend checkout/tickets/resale pages.

## Redis Keys & WebSocket Topics (Phase 2)
| Key / Topic / Channel | Purpose | TTL / Cadence |
| :--- | :--- | :--- |
| `seat:lock:{showtimeId}:{seatId}` | Layer-1 Lua batch seat lock (`{userId}:{holdToken}`) | `SEAT_LOCK_TTL_SECONDS` (600s) |
| Redis Pub/Sub `seat-events` | Cross-instance `SeatDeltaBatch` broadcast | Real-time (`150ms` outbox batch) |
| STOMP `/ws` -> `/topic/showtimes/{showtimeId}/seats` | Live seat & GA delta stream (versions monotonic) | `150ms` batched deltas |

## Open Questions / Blockers
- None.
