# ShowPass — Engineering Interview Notes

## 1. Concurrency-Safe Seat Locking (Preventing Double-Booking at Scale)
- **Two-Layer Defense:**
  - **Layer 1 (Redis Atomic Lua):** `seat:lock:{showtimeId}:{seatId}` with `SEAT_LOCK_TTL_SECONDS` (`600s`). A single Lua script validates all requested seat keys, aborts atomically if any seat is locked by another user, and sets `EX` TTLs on all seats together.
  - **Layer 2 (PostgreSQL Source of Truth):** Even if Redis is flushed (`FLUSHALL`), PostgreSQL enforces:
    - Partial unique index `ux_show_seats_booked ON show_seats (showtime_id, seat_id) WHERE status = 'BOOKED'`.
    - Optimistic CAS `UPDATE show_seats SET status = 'LOCKED', version = version + 1 WHERE id = ? AND status = 'AVAILABLE' AND version = ?`.
    - Best-available selection uses `SELECT ... FOR UPDATE SKIP LOCKED` to avoid lock contention across concurrent buyers.
    - General Admission uses atomic `UPDATE showtimes SET ga_available_count = ga_available_count - ? WHERE id = ? AND ga_available_count >= ?`.

## 2. Virtual Waiting Room & Spike Absorption
- High-demand showtimes (`is_high_demand = true`) route fans to Redis ZSET `queue:showtime:{id}` scored by `(timestampMicros, sequence)` instead of hammering PostgreSQL.
- `WaitingRoomAdmitterJob` runs every `5s` via `FixedBatchAdmissionPolicy`, popping `N` fans per batch and issuing HMAC-signed `X-Queue-Admission-Token` credentials valid for a bounded purchase window.

## 3. Idempotent Checkout, Payments & Transactional Outbox
- Every mutating hold/order/payment call requires `Idempotency-Key` backed by `idempotency_records` (payload SHA-256 hash comparison -> `422 IDEMPOTENCY_CONFLICT` on mismatch).
- `NotificationOutboxDispatcher` polls `notification_outbox` (`SKIP LOCKED`) with exponential backoff and transitions permanently failing messages to `DEAD_LETTER`.
- `BulkEventCancellationService` processes mass refunds in chunks so large arena cancellations never time out HTTP requests.

## 4. SafeTix-Style Rotating QR & Offline Gate Scanner
- `HmacTotpQrSigner` issues `SP1.<ticketId>.<15sWindow>.<hmac>` tokens with a `±1` window clock grace (`30s` total) so screenshots expire quickly.
- Gate verification executes `UPDATE tickets SET status = 'USED', used_at = NOW(), checked_in_by = ? WHERE id = ? AND status = 'ACTIVE'` atomically and supports offline IndexedDB manifests + idempotent `/api/v1/gate/sync`.
