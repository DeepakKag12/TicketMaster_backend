# ShowPass — Resume Bullets & 60-Second Pitch

## 60-Second Architectural Pitch
> "I built **ShowPass**, an enterprise-grade event ticketing platform modeled after Ticketmaster and BookMyShow. To solve double-booking under flash-sale contention, I implemented a two-layer locking engine: atomic Redis Lua batch locks backed by PostgreSQL optimistic CAS, `SKIP LOCKED` best-available allocation, and partial unique indexes—guaranteed safe even if Redis is flushed. High-demand drops absorb traffic in a Redis ZSET virtual waiting room with STOMP WebSocket live updates and `150ms` batched seat-map deltas. The platform also features composable pricing/surge/GST/promo rules, idempotent checkout with Stripe/Mock webhooks, SafeTix-style rotating HMAC-TOTP QR tickets, capped fan-to-fan resale, an Organizer Studio with CSV/analytics, and an offline-capable Gate Scanner PWA."

## Resume Bullet Points
- **Architected** a concurrency-safe ticketing engine in **Java 21 / Spring Boot 3 / PostgreSQL / Redis** using atomic Lua batch locks, `SELECT FOR UPDATE SKIP LOCKED`, optimistic CAS versioning, and partial unique indexes to guarantee zero double-bookings even under Redis failure.
- **Built** a high-demand virtual waiting room (Redis ZSET + HMAC admission tokens + STOMP WebSockets) and `@RateLimit` AOP sliding-window throttling, absorbing surge traffic before hitting PostgreSQL.
- **Designed** idempotent order & payment pipelines (`Idempotency-Key` + SHA-256 request hashing, Stripe webhook verification, transactional notification outbox with DLQ) alongside **OpenPDF** pass generation and **15-second rotating HMAC-SHA256 QR** tickets.
- **Delivered** a multi-role **React 18 / TypeScript** web app with an interactive SVG seat picker, Organizer Studio (`Recharts` analytics + CSV export + presale stages), offline-capable **IndexedDB Gate Scanner PWA**, and Admin audit console verified by **Testcontainers + Playwright E2E**.
