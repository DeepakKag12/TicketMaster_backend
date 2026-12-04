# Reverse Engineering: Anti-Scalping & Rate Limiting

## 1. Publicly Observed Behavior (Verified)
- **Per-Event Ticket Limits:** Major ticketing platforms enforce a strict per-event / per-account ticket limit (commonly 4, 6, or 8 tickets) clearly displayed on the event page and enforced before holds or checkout complete.
- **Excessive-Demand Throttling:** Rapid repeated requests (e.g., hammering seat availability, hold creation, or promo validation) return `429 Too Many Requests` with clear user-facing cooldown messaging ("Too many requests — please wait a moment and try again") and `Retry-After` headers.
- **Bot & Automated-Buyer Defenses:** Public help pages note device/session checks, single-account queue limits, and blocking of automated scraping or rapid-fire seat locking.
- **Transparent Policy Messaging:** When a fan hits a per-event limit (including across multiple orders or active holds), the error explains the remaining allowance rather than failing silently.

## 2. Inferred Architecture & Assumptions (Assumed)
- **Redis Token-Bucket / Sliding-Window Rate Limiter:** Lightweight per-user and per-IP rate limiting in Redis via atomic Lua scripts (e.g., `@RateLimit(key = ..., limit = ..., windowSeconds = ...)`) absorbs bursts before DB transactions begin.
- **Database-Backed Per-Event Ticket Cap:** While Redis can fast-reject obvious bursts, the authoritative per-event ticket cap (`existing active holds + confirmed order tickets + requested quantity <= event.maxTicketsPerUser`) MUST be enforced against PostgreSQL so Redis restarts cannot bypass scalper limits.
- **Device Fingerprint / Client Session Tracking:** Recording an optional `X-Device-Fingerprint` (hashed client signal) on queue joins and holds allows flagging or capping suspicious multi-account bursts from the same device without blocking legitimate shared household IPs.
- **RFC 9457 ProblemDetail + `Retry-After`:** Returning HTTP `429` with `Retry-After` seconds and structured `ProblemDetail` (`RATE_LIMITED`, `TICKET_LIMIT_EXCEEDED`) lets the frontend show exact countdown feedback.
