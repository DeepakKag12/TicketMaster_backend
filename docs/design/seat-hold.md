# Design: Seat Hold Lifecycle & Expiry (`design/seat-hold.md`)

## 1. Use Cases & Ownership Enforcement
- **`AcquireHoldUseCase` (`@Transactional`):**
  1. Verifies required `Idempotency-Key` header via `IdempotencyStore` (same key + same SHA-256 request body hash -> replay saved `201` response; same key + different hash -> `422 IDEMPOTENCY_CONFLICT`).
  2. Verifies showtime is `ON_SALE` and event is `ON_SALE`/`RESCHEDULED` (`status != CANCELLED/SOLD_OUT/OFF_SALE`).
  3. If caller already holds an `ACTIVE` hold for this `showtimeId`, releases that previous hold atomically within the same transaction before evaluating limits (preventing self-conflict when adjusting seat selections!).
  4. Enforces `quantity <= min(MAX_SEATS_PER_ORDER, event.ticketLimitPerOrder)` AND `(booked + active_holds + quantity) <= MAX_TICKETS_PER_USER_PER_EVENT` for `(userId, eventId)`.
  5. Delegates to `SeatSelectionStrategy` (`MANUAL` / `BEST_AVAILABLE` / `GENERAL_ADMISSION`).
  6. Inserts `seat_holds` (`ACTIVE`, `expires_at = now + SEAT_LOCK_TTL_SECONDS`) + `hold_items`, increments `showtimes.availability_version`, writes `realtime_outbox` (`SEAT_LOCKED` / `GA_UPDATED`), and stores idempotency record.
- **`GetHoldUseCase` (`GET /api/v1/holds/{holdToken}`):**
  - Verifies authenticated caller matches `seat_holds.user_id` via `Authorizer.requireSelfOrAdmin(...)`.
  - If `ACTIVE` but `expires_at <= now()`, returns `410 HOLD_EXPIRED` (or marks expired cleanly) so frontend triggers the expired modal reliably even before the 15s JobRunr sweep runs.
- **`ReleaseHoldUseCase` (`DELETE /api/v1/holds/{holdToken}`):**
  - Owner-checked; transitions `ACTIVE` -> `RELEASED`, frees `show_seats` / decrements `showtime_ga_inventory`, clears Redis locks, increments `availability_version`, and emits `SEAT_RELEASED` / `GA_UPDATED` outbox events.

## 2. JobRunr Recurring Expiry Sweeper (`ExpiredHoldCleanupJob`)
- Registered as a recurring JobRunr job every 15 seconds (`*/15 * * * * *` via JobRunr `BackgroundJob.scheduleRecurrently` or `@Recurring` on PostgreSQL `StorageProvider`).
- Runs safe idempotent batch SQL with `FOR UPDATE SKIP LOCKED` on `seat_holds WHERE status = 'ACTIVE' AND expires_at <= now() LIMIT 200` so horizontal API replicas never race or double-release.
- Releases `show_seats` ONLY when `locked_by_user_id = hold.user_id` and `locked_until <= now()` (prevents clobbering a newer hold acquired after expiry!).

## 3. SOLID Checklist
- **S:** Acquire, inspect, release, and background expiry each live in focused single-purpose services.
- **O:** Hold expiry actions delegate through `SeatInventory` & `RealtimeOutboxWriter` ports cleanly.
- **L:** Both explicit `ReleaseHoldUseCase` and `ExpiredHoldCleanupJob` uphold identical `show_seats` + `showtime_ga_inventory` + `realtime_outbox` state invariants.
- **I:** Separate small `SeatHoldStore`, `IdempotencyStore`, `SeatLockManager`, `SeatInventory` ports.
- **D:** Uses `Clock` abstraction everywhere so hold expiry is deterministically unit- and integration-tested.
