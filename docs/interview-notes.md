# ShowPass — Engineering Interview Notes

Use this guide to explain **ShowPass** clearly in backend, full-stack, and system-design interviews. Every mechanism below maps directly to implemented code in `backend/` and `frontend/`.

---

## 1. Architecture & Tech Stack (How to Explain It in 30 Seconds)
- **Backend:** Java 21, Spring Boot 3.3, **Hexagonal Architecture (Ports & Adapters)** strictly enforced by **ArchUnit** (`ArchitectureTest`):
  - `domain` (pure Java models, value objects, domain exceptions, port interfaces — zero Spring/JPA dependencies)
  - `application` (use cases & orchestration)
  - `infrastructure` (Spring Security, Nimbus HS256 JWT + Argon2id, JDBC/JPA adapters, Upstash Redis/Redisson, Flyway migrations)
  - `interfaces` (versioned `/api/v1/...` REST controllers, RFC 7807 `ProblemDetail` error handling via `GlobalExceptionHandler`, STOMP WebSockets)
- **Frontend:** React 18, TypeScript, Vite, Tailwind CSS, Zustand, TanStack Query, React Router, Vitest, Playwright E2E.
- **Cloud Data Layer:**
  - **Neon PostgreSQL (`showpass_db`)** — Pooled runtime connections (`-pooler`) + direct host for Flyway DDL migrations (`V1`–`V5`), `pg_trgm` typo-tolerant search, weighted `tsvector` GIN full-text search, and partial unique indexes.
  - **Upstash Redis (TLS `rediss://`, port `6379`)** — Atomic Lua seat-lock scripts, ZSET virtual waiting room queues, `@RateLimit` sliding-window counters, JWT JTI revocation store, and typed JSON read-through caches.

---

## 2. Concurrency-Safe Seat Locking (Preventing Double-Booking at Scale)
**Interview Question:** *"Two users click the same seat at the exact same millisecond. What happens?"*

- **Two-Layer Defense:**
  - **Layer 1 — Redis Atomic Lua (`seat:lock:{showtimeId}:{seatId}`, `600s` TTL):** A single Lua script checks all requested seat keys atomically; if any seat is already locked by another user, it aborts the whole batch without partial locks; otherwise it sets `EX` TTLs on all seats together.
  - **Layer 2 — PostgreSQL Source of Truth:** Even if Redis is flushed or restarts, PostgreSQL invariants prevent double-booking:
    - Partial unique index `ux_show_seats_booked ON show_seats (showtime_id, seat_id) WHERE status IN ('HELD', 'BOOKED')` (enforces uniqueness at the DB level).
    - Optimistic CAS update (`WHERE id = ? AND status = 'AVAILABLE' AND version = ?`).
    - Best-available seat allocation uses `SELECT ... FOR UPDATE SKIP LOCKED` so concurrent buyers never block each other waiting on the same row lock.
    - General Admission (GA) / Workshops use atomic capacity decrement: `UPDATE showtimes SET ga_available_count = ga_available_count - ? WHERE id = ? AND ga_available_count >= ?`.

---

## 3. BookMyShow-Style Category-Specific Seat & Pass Booking
**Interview Question:** *"How did you avoid a one-size-fits-all seat picker for different event types?"*

- The backend exposes `eventCategory` (`SPORTS`, `CONCERTS`, `MOVIES`, `COMEDY`, `THEATRE`, `WORKSHOPS`) in `SeatMapShowtimeSummary` (`GET /api/v1/showtimes/{id}/seat-map`).
- `ShowtimeSeatsPage.tsx` branches cleanly by `eventCategory` while sharing one unified hold/checkout pipeline:
  - **Sports (`SPORTS`) → `SportsStadiumView.tsx`:** Interactive radial cricket/stadium bowl where fans pick stands/pavilions (North Pavilion, South Stand, Corporate Box, etc.) with live seat counts and tier pricing before drilling into seats.
  - **Workshops (`WORKSHOPS`) → `WorkshopPassPicker.tsx`:** Pass-quantity / ticket-tier picker (single or group passes, capacity-aware) instead of a cinema grid.
  - **Movies / Concerts / Comedy / Theatre → `SeatCanvasSvg.tsx`:** Category-tailored SVG layouts (curved cinema screen with Royal/Club/Executive tiers, concert stage + standing/VIP pit, intimate comedy stage, and theatre proscenium arch) with live WebSocket delta updates (`150ms` batched STOMP broadcasts).

---

## 4. Virtual Waiting Room & Spike Absorption
**Interview Question:** *"How do you protect PostgreSQL during a Coldplay/IPL ticket drop?"*

- High-demand showtimes (`is_high_demand = true`) route fans into a **Redis ZSET** (`queue:showtime:{id}`) scored by `(timestampMicros, sequence)` instead of hitting PostgreSQL directly.
- `WaitingRoomAdmitterJob` runs every `5s` (`FixedBatchAdmissionPolicy`), pops `N` users per batch, and issues HMAC-signed `X-Queue-Admission-Token` credentials valid for a bounded purchase window.
- Live queue position and admission status stream to the browser over STOMP WebSockets.

---

## 5. Idempotent Checkout, Payments & Transactional Outbox
**Interview Question:** *"What if the user's network drops after payment or the client retries checkout?"*

- **Idempotency Keys:** Mutating hold/order/payment endpoints require `Idempotency-Key` stored in `idempotency_records` with a **SHA-256 request payload hash**. Exact retries replay the stored response; mismatched payloads return `422 IDEMPOTENCY_CONFLICT`.
- **Pricing & Fees:** Composable server-side pricing engine (`CONVENIENCE_FEE`, `FACILITY_FEE`, `PROCESSING_FEE`, `GST` from `fee_schedules`, plus promo codes) so clients never compute authoritative totals.
- **Transactional Outbox:** Order confirmations and emails are written to `notification_outbox` in the same DB transaction as the booking, then dispatched asynchronously via `SKIP LOCKED` polling with exponential backoff and a `DEAD_LETTER` fallback.
- **Bulk Cancellations:** `BulkEventCancellationService` processes mass refunds in bounded chunks so large stadium cancellations never time out HTTP requests.

---

## 6. Authentication, SafeTix Rotating QR & Offline Gate Scanner
- **Dual-Token Auth:** Short-lived stateless JWT (`HS256`, `sub`, `role`, `jti`) + opaque rotating refresh token stored as a **SHA-256 hash** in PostgreSQL (`HttpOnly` `SameSite` cookie `showpass_refresh`). Presenting an already-rotated refresh token revokes the entire token family (`401 TOKEN_REUSE_DETECTED`) and writes an append-only `audit_logs` entry.
- **Rotating QR Tickets (`HmacTotpQrSigner`):** Generates `SP1.<ticketId>.<15sWindow>.<hmac>` tokens with a `±1` window grace (`30s` total) so static screenshots cannot be shared at venue gates.
- **Offline Gate Scanner (`/scanner`):** Atomic check-in (`UPDATE tickets SET status = 'USED', used_at = NOW() WHERE id = ? AND status = 'ACTIVE'`) plus IndexedDB offline manifest caching and idempotent `/api/v1/gate/sync`.

---

## 7. Likely Interview Follow-Ups & Crisp Answers
1. **Why Hexagonal Architecture + ArchUnit?**
   Prevents business rules (seat locking, pricing, auth token reuse detection) from leaking Spring/SQL details, and `ArchitectureTest` fails CI automatically if anyone imports `infrastructure` inside `domain`.
2. **Why Neon + Upstash?**
   Neon separates pooled runtime queries from direct DDL migrations (`Flyway`) and gives full PostgreSQL features (`pg_trgm`, `tsvector`, `SKIP LOCKED`, partial unique indexes). Upstash provides TLS-secured serverless Redis for atomic Lua locks, ZSET queues, and rate limits.
3. **Why both `SELECT ... FOR UPDATE SKIP LOCKED` and optimistic CAS?**
   `SKIP LOCKED` is ideal for "pick best available N seats" without thread pileups; optimistic `version` CAS protects explicit user-chosen seat transitions.
4. **How did you verify correctness?**
   - **Backend:** 32 Maven Surefire unit/contract/ArchUnit tests (`mvnw.cmd test`) + Spotless formatting.
   - **Frontend:** ESLint, `tsc -b --noEmit`, 11 Vitest files (20 tests), Vite production build, and Playwright E2E tests against the live Neon + Upstash backend.
