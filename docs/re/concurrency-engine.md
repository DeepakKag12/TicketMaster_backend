# RE: Concurrency-Safe Booking Engine (`re/concurrency-engine.md`)

## 1. The Core Problem
During a high-demand India stadium tour drop (e.g., Coldplay at DY Patil Stadium), thousands of fans submit hold requests for the exact same front-row seats (`Section VIP Row A Seats 1–4`) or the last 5 GA Standing Pit tickets within the same millisecond. Naive read-then-write (`SELECT status` -> `if AVAILABLE` -> `UPDATE`) leaks classic **TOCTOU (Time-of-Check to Time-of-Use)** race conditions, resulting in double holds or oversold GA inventory.

## 2. Two-Layer Defense-in-Depth Architecture
1. **Layer 1 — Redis Fast Gate (`SeatLockManager` / `RedisSeatLockManager`):**
   - Uses an **atomic Redis Lua script** for reserved seat batches (`seat:lock:{showtimeId}:{seatId}` -> `{userId}:{holdToken}` with `EX = SEAT_LOCK_TTL_SECONDS`).
   - Lua checks all requested keys first; if ANY key is held by another user/token, it rejects immediately without writing partial locks (all-or-nothing!).
   - Rejects obvious burst contention in `< 1ms` in memory before touching PostgreSQL connection pools.
   - **Failure / Flush Resilience:** If Redis is unreachable, throws a transient connection error, or is completely flushed (`FLUSHALL`), Layer 1 falls back / yields cleanly to Layer 2 — **Redis never acts as the sole source of truth.**

2. **Layer 2 — PostgreSQL Authoritative Guard (`SeatInventory` / `PostgresSeatInventoryAdapter`):**
   - **Reserved Manual Selection:** Single atomic conditional statement inside one `@Transactional` boundary:
     ```sql
     UPDATE show_seats
     SET status = 'LOCKED', locked_by_user_id = ?, locked_until = ?, version = version + 1
     WHERE showtime_id = ?
       AND seat_id IN (...)
       AND (status = 'AVAILABLE' OR (status = 'LOCKED' AND locked_until < now()))
     ```
     If `updatedRows != requestedSeatIds.size()`, the transaction **rolls back immediately**, Redis locks acquired in Layer 1 are compensated/deleted, and a `409 SEAT_TAKEN` payload returns the exact conflicting seat IDs + suggested nearby seats!
   - **Best-Available Selection:** Locks candidate rows in PostgreSQL using `SELECT ... FROM show_seats ... WHERE showtime_id = ? AND (status = 'AVAILABLE' OR (status = 'LOCKED' AND locked_until < now())) FOR UPDATE SKIP LOCKED` so concurrent Best-Available callers smoothly skip rows locked by sibling transactions without blocking!
   - **General Admission (GA) Counter:** Single atomic conditional increment:
     ```sql
     UPDATE showtime_ga_inventory
     SET sold_or_held = sold_or_held + :qty, version = version + 1
     WHERE showtime_id = :showtimeId
       AND section_id = :sectionId
       AND sold_or_held + :qty <= capacity
     ```
     `updatedRows == 0` rolls back cleanly and returns `409 GA_SOLD_OUT`.
   - **Final Sell Invariant:** Partial unique index `ux_show_seats_booked` (`WHERE status = 'BOOKED'`) already guarantees two booked records can never exist for the same `(showtime_id, seat_id)`.

3. **Idempotency (`Idempotency-Key`):**
   - Every `POST /holds` hashes the canonical request body (SHA-256).
   - Replay with the same `(idempotency_key, user_id)` and matching `request_hash` returns the exact stored status + JSON body (without re-locking or failing with `409`).
   - Replay with the same key and **different** `request_hash` returns `422 IDEMPOTENCY_CONFLICT`.

## 3. Trade-offs Documented
- **Redis Lua + PostgreSQL CAS vs. Redis-only locks:** Slightly higher per-success latency (~5–15ms vs <1ms for Redis-only) because every successful hold commits durably to PostgreSQL + transactional outbox, **in exchange for zero double-booking / zero oversell even under Redis crash, split-brain, or flush.**
- **Optimistic Conditional `UPDATE` vs. Serializable Isolation:** Avoids whole-table `SERIALIZABLE` retry storms under 10k req/s contention while achieving exact row-level linearization inside PostgreSQL.

## 4. Verified vs Assumed
- **Verified (Public Distributed Systems & Ticketing Engineering Articles):** Two-tier memory gate + durable relational guard with conditional `UPDATE` / `FOR UPDATE SKIP LOCKED` + `Idempotency-Key` is standard across high-concurrency ticketing platforms.
- **Assumed:** Exact proprietary sharding/partitioning topology inside Ticketmaster's internal inventory engine (we model single-cluster PostgreSQL 16 + Redisson/Lua per showtime cleanly for our showcase).
