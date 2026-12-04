# Design: Anti-Scalping & Rate Limiting

## 1. Architecture
- **Annotation + AOP (`@RateLimit` & `RateLimitAspect`):**
  - `@RateLimit(scope = "hold-acquire", limit = 15, windowSeconds = 60, by = RateLimitKeyType.USER_OR_IP)` placed on high-value controller endpoints (`HoldController`, `WaitingRoomController`, `PricingController`).
  - `RedisRateLimiter` executes an atomic Lua sliding/fixed-window counter (`INCR` + `EXPIRE` on first hit, returning `[allowed (0|1), remaining, resetSeconds]`).
  - Fail-open if Redis is temporarily unavailable (logs warning, does not crash checkout) while DB constraints remain intact.
  - On rejection (`allowed == 0`), throws `RateLimitExceededException` -> `GlobalExceptionHandler` returns HTTP `429 Too Many Requests` with `Retry-After` header and `ErrorCode.RATE_LIMITED` RFC 9457 ProblemDetail.
- **DB-Backed Per-Event Ticket Cap (`EventTicketLimitChecker`):**
  - Executed inside `AcquireHoldUseCase` within the DB transaction before inserting a hold:
  - Computes `existingHeldSeats` (non-expired `ACTIVE` holds for `(userId, eventId)` excluding current idempotency key) + `confirmedOrderSeats` (placeholder `0` in Phase 3, wired to `order_items` in Phase 4) + `requestedQuantity`.
  - Compares against `events.max_tickets_per_user` (default `4` or `6`).
  - If exceeded, throws `DomainException(HttpStatus.CONFLICT, ErrorCode.TICKET_LIMIT_EXCEEDED, ...)` with clear remaining-allowance message.
- **Device Fingerprint Signal (`X-Device-Fingerprint`):**
  - `HoldController` and `WaitingRoomController` accept optional `X-Device-Fingerprint` header (stored hashed in `seat_holds.device_fingerprint` and tracked in Redis `rl:device:{eventId}:{fp}` with a soft cap) to deter multi-account scalping from the same browser.

## 2. SOLID Checklist
- **SRP:** `RateLimitAspect` handles HTTP throttling; `EventTicketLimitChecker` handles authoritative DB ticket-cap enforcement.
- **OCP:** Adding `@RateLimit` to any controller method extends throttling declaratively.
- **DIP:** `RateLimitAspect` depends on `RateLimiter` domain port, not Redis directly.
