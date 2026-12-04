# ShowPass — Project State

- **Current Phase:** Phase 5 — Organizer Studio, Gate Scanner, RBAC & Audit, Portfolio Polish (**COMPLETE** — Verified `32/32` unit/ArchUnit + `13/13` Testcontainers ITs + `18/18` Vitest + `7/7` Playwright E2E)
- **Backend Branch:** `phase-5-delivery` (`v1.0.0`)
- **Frontend Branch:** `phase-5-delivery` (`v1.0.0`)

## Done Features
- **Phase 1 (`phase-1-complete`):** Env validation, Flyway `V1__core_schema.sql`, Argon2/JWT auth + rotating refresh cookies + RBAC, Indian catalog seed (`10` cities, `16` venues, `26` attractions, `72` events, `144` showtimes, `21,726` `show_seats`), discovery, FTS + `pg_trgm` typo search, Redis read-through cache, favorites, BookMyShow-style frontend shell.
- **Phase 2 (`phase-2-complete`):** Interactive SVG seat map, dual-layer Redis Lua + Postgres CAS/SKIP LOCKED/GA holds, JobRunr hold expiry, `150ms` transactional outbox + Redis Pub/Sub -> STOMP live sync.
- **Phase 3 (`phase-3-complete`):** Virtual waiting room (`RedisQueueStore` + `FixedBatchAdmissionPolicy` + STOMP `/topic/queue/{showtimeId}`), `@RateLimit` AOP + device fingerprint + per-event caps, composable pricing/fee/GST/promo engine (`WELCOME10`, `EARLYBIRD`, `SHOWPASS500`, `EXPIRED20`), k6 `queue-surge.js`.
- **Phase 4 (`phase-4-complete`):** Idempotent checkout & `PaymentGateway` (`Mock` + `Stripe` webhooks), JobRunr `NotificationOutboxDispatcher` + Thymeleaf email templates, `HmacTotpQrSigner` rotating QR + OpenPDF tickets, policy refunds + bulk cancellation, verified transfers, capped (`<=115%`) resale.
- **Phase 5 Backend (`phase-5-delivery`):**
  - RE + Design docs: `re/{organizer,presale,scanner,rbac-audit}.md`, `design/{...}.md`, `permissions.md`, updated `erd.md`, `INTERFACES.md`, `DECISIONS.md` (`ADR-023`–`ADR-025`).
  - Portfolio & Ops docs: `interview-notes.md`, `resume-and-pitch.md`, `FEATURES.md`, `ENV-SETUP.md`, updated `README.md`.
  - Flyway `V5__organizer_presale.sql` (`organizer_profiles`, `presale_stages`, `presale_codes`, `presale_redemptions`, `event_staff`, `check_in_logs`, `Role.SCANNER`, `events.moderation_status`).
  - Organizer Studio (`/api/v1/organizer/**`, `LocalImageStorageAdapter` under `/api/v1/assets/posters/**`, CSV export, analytics), Presale stages (`/api/v1/events/*/sale-status` + `AcquireHoldUseCase` enforcement), Gate Scanner (`/api/v1/gate/verify`, offline manifest + `/sync`), Admin Console (`/api/v1/admin/**` + `audit_logs`).
  - `DeliveryPhase5UnitTest` (2/2) + `DeliveryPhase5IT` (`32/32` unit + `13/13` ITs).
- **Phase 5 Frontend (`phase-5-delivery`):**
  - `delivery-api.ts`, `offline-gate-db.ts` (IndexedDB manifest + offline scan queue), `OrganizerPage.tsx` (Recharts analytics + showtimes + presales + staff), `ScannerPage.tsx` (PWA online/offline check-in), `AdminPage.tsx` (moderation + audit logs).
  - Vitest `18/18` + Playwright `e2e/phase5.spec.ts` (`7/7` E2E specs passing).

## In-Progress Item
- None (Phase 5 complete and tagged `v1.0.0`).

## Exact Next 3 Steps
1. Create branch `phase-6-ui-redesign` in frontend repo only.
2. Capture `before/` Playwright screenshots at `360px` & `1280px` light/dark and write `ui-redesign-audit.md`.
3. Execute BookMyShow-style dense UI redesign across all screens, capture `after/` screenshots, verify, and tag `phase-6-complete`.

## Redis Keys & WebSocket Topics (Phase 2)
| Key / Topic / Channel | Purpose | TTL / Cadence |
| :--- | :--- | :--- |
| `seat:lock:{showtimeId}:{seatId}` | Layer-1 Lua batch seat lock (`{userId}:{holdToken}`) | `SEAT_LOCK_TTL_SECONDS` (600s) |
| Redis Pub/Sub `seat-events` | Cross-instance `SeatDeltaBatch` broadcast | Real-time (`150ms` outbox batch) |
| STOMP `/ws` -> `/topic/showtimes/{showtimeId}/seats` | Live seat & GA delta stream (versions monotonic) | `150ms` batched deltas |

## Open Questions / Blockers
- None.
