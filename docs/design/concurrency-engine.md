# Design: Two-Layer Concurrency Engine (`design/concurrency-engine.md`)

## 1. Architecture Components
- **Port `SeatLockManager` (`com.showpass.domain.port`):**
  - `SeatLockResult tryAcquireBatch(UUID showtimeId, List<UUID> seatIds, UUID userId, String holdToken, Duration ttl)`
  - `void releaseBatch(UUID showtimeId, List<UUID> seatIds, UUID userId, String holdToken)`
  - Implementations: `RedisSeatLockManager` (atomic Lua script) and `NoOpSeatLockManager` (test/fallback validation proving DB-only safety).
- **Redis Lua Script (All-or-Nothing Batch Lock):**
  - Keys: `seat:lock:{showtimeId}:{seatId}` for every `seatId` in sorted canonical order.
  - Step 1: Loop all `KEYS`; if any key exists with value != `{userId}:{holdToken}` (or any other lock owner), return conflicting index/seat immediately without mutating Redis.
  - Step 2: Loop all `KEYS` and execute `SET key "{userId}:{holdToken}" EX ttl`.
  - Release Lua: checks `GET key == "{userId}:{holdToken}"` before `DEL` so an expired lock owner can never accidentally delete another fan's newer lock!
  - Fail-Open Policy on Redis Errors: If Redis throws connection/timeout exception, `RedisSeatLockManager` logs a warning metric and returns `BYPASSED` so Layer 2 PostgreSQL still serves holds accurately without downtime.
- **Port `SeatInventory` (`com.showpass.domain.port`):**
  - Implemented by `PostgresSeatInventoryAdapter` using `NamedParameterJdbcTemplate` inside active Spring transactions:
    - Manual batch lock: `UPDATE show_seats SET status='LOCKED', locked_by_user_id=:uid, locked_until=:until, version=version+1 WHERE showtime_id=:st AND seat_id IN (:ids) AND (status='AVAILABLE' OR (status='LOCKED' AND locked_until < :now))`
    - Best-available selection: `SELECT ... FROM show_seats ... FOR UPDATE SKIP LOCKED` followed by targeted `UPDATE show_seats` for selected seat IDs.
    - GA reservation: `UPDATE showtime_ga_inventory SET sold_or_held = sold_or_held + :qty, version = version + 1 WHERE showtime_id = :st AND section_id = :sec AND sold_or_held + :qty <= capacity`
    - Release/Expiry unlock: guarded `UPDATE` matching `locked_by_user_id` & `status = 'LOCKED'`.
- **Compensation Rule:** Whenever `PostgresSeatInventoryAdapter` rolls back with `SeatTakenException`, an after-rollback transaction synchronization hook (`TransactionSynchronizationManager.registerSynchronization`) deletes any Layer-1 Redis locks acquired during that attempt!

## 2. SOLID Checklist
- **S:** Redis memory gating (`RedisSeatLockManager`) is strictly isolated from durable SQL locking (`PostgresSeatInventoryAdapter`).
- **O:** Swapping lock backend or adding metrics wrappers requires zero change to use cases.
- **L:** Both `RedisSeatLockManager` and `NoOpSeatLockManager` satisfy `SeatLockManager` contract tests cleanly.
- **I:** `SeatLockManager` has only 2 focused methods (`tryAcquireBatch`, `releaseBatch`); `SeatInventory` exposes explicit atomic inventory primitives.
- **D:** `AcquireHoldUseCase` & strategies depend on ports, never directly on Redisson or `JdbcTemplate`.
