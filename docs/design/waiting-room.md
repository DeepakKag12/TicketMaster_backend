# Design: Virtual Waiting Room (`WaitingRoomService`)

## 1. Hexagonal Architecture & Ports
- **Domain Models (`com.showpass.domain.model.WaitingRoomModels`):**
  - `QueueStatus`: `NONE` | `QUEUED` | `ADMITTED`
  - `QueueEntrySnapshot`: `(showtimeId, userId, status, position, totalWaiting, estimatedWaitSeconds, admissionToken, admissionExpiresAt, batchSize, intervalSeconds, highDemand)`
  - `QueueAdmissionClaims`: `(showtimeId, userId, issuedAt, expiresAt, jti)`
- **Domain Ports (`com.showpass.domain.port`):**
  - `QueueStore`:
    - `QueueJoinResult join(UUID showtimeId, UUID userId, Instant now)`
    - `QueuePositionSnapshot getStatus(UUID showtimeId, UUID userId)`
    - `List<UUID> popNextBatch(UUID showtimeId, int batchSize, Duration admissionTtl, Instant now)`
    - `boolean isAdmitted(UUID showtimeId, UUID userId)`
    - `void leave(UUID showtimeId, UUID userId)`
    - `void configureRoom(UUID showtimeId, int batchSize, int intervalSeconds)`
    - `List<UUID> activeShowtimeIds()`
    - `long waitingCount(UUID showtimeId)`
  - `AdmissionPolicy`:
    - `int computeBatchSize(UUID showtimeId, long waitingCount, int configuredBatchSize)`
  - `QueueTokenSigner`:
    - `String issueAdmissionToken(UUID showtimeId, UUID userId, Instant expiresAt)`
    - `Optional<QueueAdmissionClaims> verifyAdmissionToken(String token, UUID expectedShowtimeId, UUID expectedUserId, Instant now)`
  - `QueueRealtimePublisher`:
    - `void publishBatchUpdate(UUID showtimeId, long totalWaiting, int admittedCount, Instant timestamp)`
    - `void publishUserAdmitted(UUID showtimeId, UUID userId, String admissionToken, Instant expiresAt)`
- **Application Service (`com.showpass.application.usecase.demand.WaitingRoomService`):**
  - Handles `joinQueue`, `getStatus`, `leaveQueue`, `admitNextBatch`, `verifyAdmissionOrThrow`, `configureQueue`, and `triggerDevBurst` (for local demo/E2E testing).
  - High-demand check: reads `showtimes.is_high_demand`. Non-high-demand showtimes bypass the queue (`status = ADMITTED` without needing a queue token).
- **Infrastructure (`com.showpass.infrastructure`):**
  - `RedisQueueStore`:
    - `queue:room:{showtimeId}` (Redis `ZSET`, score = epoch millis * 1000 + atomic sequence mod 1000 via Lua or `INCR queue:seq:{showtimeId}` for strict FIFO tie-breaking)
    - `queue:admitted:{showtimeId}:{userId}` (Redis `STRING` with `EX = admissionTtlSeconds`, default 600s)
    - `queue:config:{showtimeId}` (Redis `HASH` `{batchSize, intervalSeconds}`)
    - `queue:active_rooms` (Redis `SET` of showtimes with waiting users)
  - `FixedBatchAdmissionPolicy`: default `AdmissionPolicy` returning configured `batchSize`.
  - `HmacQueueTokenSigner`: signs HMAC-SHA256 compact tokens using `app.jwt.secret` (or dedicated key) with `showtimeId`, `userId`, `exp`, `jti`.
  - `WaitingRoomAdmitterJob`: `@Scheduled(fixedDelay = 3000)` + `@ConditionalOnProperty(name = "showpass.seed.exit-after-run", havingValue = "false", matchIfMissing = true)` pops next batch per configured interval and broadcasts STOMP updates to `/topic/queue/{showtimeId}` and `/topic/queue/{showtimeId}/user/{userId}`.
- **REST Guard:**
  - `AcquireHoldUseCase` and `GetSeatMapController` (optionally) check `X-Queue-Admission-Token` when `showtimes.is_high_demand = true`. Specifically, `POST /api/v1/holds` enforces valid admission token (or active Redis `queue:admitted` entry) for `is_high_demand = true` showtimes, returning `403 QUEUE_ADMISSION_REQUIRED` if missing/expired.

## 2. SOLID Checklist
- **SRP:** `RedisQueueStore` handles Redis ZSET/TTL state only; `HmacQueueTokenSigner` handles crypto signing/verifying; `WaitingRoomService` orchestrates business rules.
- **OCP:** New admission algorithms (e.g., adaptive load-based batching) implement `AdmissionPolicy` without modifying `WaitingRoomService`.
- **LSP:** Any `QueueStore` implementation honors idempotent `join()` and FIFO `popNextBatch()`.
- **ISP:** `QueueStore`, `AdmissionPolicy`, and `QueueTokenSigner` are small focused ports.
- **DIP:** `WaitingRoomService` and `AcquireHoldUseCase` depend only on domain ports.
