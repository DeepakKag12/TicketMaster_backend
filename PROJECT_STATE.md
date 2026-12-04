# ShowPass — Project State

- **Current Phase:** Phase 4 — Checkout, Payments, Notifications, QR Tickets, Refunds, Transfer & Resale (**COMPLETE** — Verified `30/30` unit + `12/12` Testcontainers ITs + `16/16` Vitest + `6/6` Playwright E2E)
- **Backend Branch:** `phase-4-orders`
- **Frontend Branch:** `phase-4-orders`

## Done Features
- **Phase 1 (`phase-1-complete`):** Env validation, Flyway `V1__core_schema.sql`, Argon2/JWT auth + rotating refresh cookies + RBAC, Indian catalog seed (`10` cities, `16` venues, `26` attractions, `72` events, `144` showtimes, `21,726` `show_seats`), discovery, FTS + `pg_trgm` typo search, Redis read-through cache, favorites, BookMyShow-style frontend shell.
- **Phase 2 (`phase-2-complete`):** Interactive SVG seat map, dual-layer Redis Lua + Postgres CAS/SKIP LOCKED/GA holds, JobRunr hold expiry, `150ms` transactional outbox + Redis Pub/Sub -> STOMP live sync.
- **Phase 3 (`phase-3-complete`):** Virtual waiting room (`RedisQueueStore` + `FixedBatchAdmissionPolicy` + STOMP `/topic/queue/{showtimeId}`), `@RateLimit` AOP + device fingerprint + per-event caps, composable pricing/fee/GST/promo engine (`WELCOME10`, `EARLYBIRD`, `SHOWPASS500`, `EXPIRED20`), k6 `queue-surge.js`.
- **Phase 4 Backend (`phase-4-orders`):**
  - RE + Design docs: `re/{checkout,payments,notifications,tickets-qr,refunds-event-status,transfer,resale,my-orders}.md` and `design/{...}.md`.
  - Updated `erd.md`, `openapi.yaml` (+ regenerated `api-types.generated.ts`), `INTERFACES.md`, `DECISIONS.md` (`ADR-020`–`ADR-022`).
  - Flyway `V4__orders_tickets_resale.sql` (`orders`, `order_items`, `payments`, `payment_webhook_events`, `tickets`, `ticket_transfers`, `resale_listings`, `refunds`, `notification_outbox`).
  - Idempotent checkout & payment state machine (`CreateOrderUseCase`, `PayOrderUseCase`, `ConfirmOrderUseCase`, `MockPaymentGateway`, `StripePaymentGateway` + webhook signature verification).
  - Transactional `NotificationOutboxDispatcher` + `SmtpEmailSender` + 4 Thymeleaf email templates (`order-confirmed`, `order-refunded`, `ticket-transfer`, `event-cancelled`).
  - SafeTix-style rotating HMAC-TOTP QR (`HmacTotpQrSigner`, `30s` window) + `OpenPdfTicketRenderer` PDF pass generation.
  - Policy-driven refunds (`StandardRefundPolicy`, `RefundOrderUseCase`, `UpdateEventStatusUseCase`, `BulkEventCancellationService`), verified ticket transfers (`TransferTicketUseCase`), and capped fan-to-fan resale (`ResaleUseCase`, `<= 115%` face value).
  - `Phase4UnitTest` + `MockPaymentGatewayContractTest` (`30/30` unit) and `CheckoutAndLifecycleIT` (`12/12` ITs).
- **Phase 4 Frontend (`phase-4-orders`):**
  - `orders-api.ts`, `CheckoutPage`, `OrderConfirmationPage`, `MyTicketsPage`, `RotatingQrModal` (`qrcode.react`), `TransferAcceptPage`, `ResaleMarketplacePage`.
  - Vitest `16/16` + Playwright `e2e/phase4.spec.ts` (`6/6` E2E specs passing).

## In-Progress Item
- None (Phase 4 complete and ready to tag `phase-4-complete`).

## Exact Next 3 Steps
1. Create branch `phase-5-delivery` in both repos.
2. Write Phase 5 RE + Design docs (`organizer`, `presale`, `scanner`, `rbac-audit`), update `erd.md`, `INTERFACES.md`, `DECISIONS.md`, `permissions.md`, `openapi.yaml` (+ `npm run api:types`).
3. Implement `V5__organizer_presale.sql`, Organizer Studio, Presale & on-sale stages, Gate Scanner (`/api/v1/gate/verify` + offline PWA), full RBAC & `audit_logs`, EXPLAIN/SOLID/security audits, and portfolio docs.

## Redis Keys & WebSocket Topics (Phase 2)
| Key / Topic / Channel | Purpose | TTL / Cadence |
| :--- | :--- | :--- |
| `seat:lock:{showtimeId}:{seatId}` | Layer-1 Lua batch seat lock (`{userId}:{holdToken}`) | `SEAT_LOCK_TTL_SECONDS` (600s) |
| Redis Pub/Sub `seat-events` | Cross-instance `SeatDeltaBatch` broadcast | Real-time (`150ms` outbox batch) |
| STOMP `/ws` -> `/topic/showtimes/{showtimeId}/seats` | Live seat & GA delta stream (versions monotonic) | `150ms` batched deltas |

## Open Questions / Blockers
- None.
