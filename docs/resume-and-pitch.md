# ShowPass — Resume Bullets & 60-Second Pitch

## 60-Second Architectural Pitch
> "I built **ShowPass**, a full-stack event ticketing platform modeled after BookMyShow and Ticketmaster, running on **Java 21 / Spring Boot 3**, **React 18 / TypeScript**, **Neon PostgreSQL**, and **Upstash Redis**. To prevent double-booking under flash-sale contention, I implemented a two-layer locking engine: atomic Redis Lua batch locks backed by PostgreSQL optimistic CAS, `SELECT FOR UPDATE SKIP LOCKED`, and partial unique indexes—guaranteed safe even if Redis restarts. High-demand drops absorb spikes in a Redis ZSET virtual waiting room with HMAC admission tokens and STOMP WebSocket updates. On the frontend, booking adapts dynamically by event category—offering an interactive radial stadium stand picker for sports, pass pickers for workshops, and stage/screen SVG seat maps for concerts, movies, theatre, and comedy—alongside idempotent checkout, rotating 15-second HMAC QR tickets, and an offline-capable Gate Scanner."

---

## Resume Bullet Points (Pick 3–4 Based on Role)

### Backend / Full-Stack Focus (Recommended)
- **Architected** a concurrency-safe event ticketing platform (**ShowPass**) in **Java 21, Spring Boot 3, Neon PostgreSQL, and Upstash Redis (TLS)** using Hexagonal Architecture enforced by **ArchUnit**, guaranteeing zero double-bookings via atomic Redis Lua batch locks, `SELECT FOR UPDATE SKIP LOCKED`, optimistic CAS versioning, and partial unique indexes.
- **Engineered** a high-demand virtual waiting room (Redis ZSET + HMAC admission tokens + STOMP WebSockets) and `@RateLimit` AOP sliding-window throttling to absorb surge traffic before hitting PostgreSQL.
- **Implemented** idempotent checkout and payment pipelines (`Idempotency-Key` + SHA-256 payload hashing, composable GST/convenience fee schedules, transactional notification outbox with DLQ) plus **OpenPDF** pass generation and **15-second rotating HMAC-SHA256 QR** tickets.
- **Built** a **React 18 / TypeScript / Tailwind** web app featuring BookMyShow-style category-specific booking flows (interactive stadium stand selector for sports, pass picker for workshops, and live SVG seat maps for movies/concerts), **pg_trgm** typo-tolerant search, and an offline-capable **IndexedDB Gate Scanner**, verified with **Vitest, JUnit 5, ArchUnit, and Playwright E2E**.

### Shorter 2-Bullet Version (For 1-Page Resumes)
- **Built ShowPass** (**Java 21 / Spring Boot 3 / React 18 / Neon PostgreSQL / Upstash Redis**), a BookMyShow-inspired ticketing platform with Hexagonal Architecture (**ArchUnit**), two-layer concurrency-safe seat locking (Redis Lua + `SKIP LOCKED` + partial unique indexes), and a Redis ZSET virtual waiting room with STOMP WebSockets.
- **Delivered** category-adaptive booking UIs (stadium stands, workshop passes, live SVG seat maps), idempotent checkout (`Idempotency-Key` + transactional outbox), **15s rotating HMAC QR** passes, and an offline **IndexedDB Gate Scanner**, backed by **JUnit 5, Vitest, and Playwright E2E** tests.

---

## Skills & Keywords to List on Resume
- **Languages & Frameworks:** Java 21, Spring Boot 3, Spring Security, TypeScript, React 18, Tailwind CSS, Vite
- **Databases & Caching:** PostgreSQL (Neon, Flyway, `pg_trgm`, `tsvector` GIN, `SKIP LOCKED`), Redis (Upstash TLS, Lua Scripting, ZSETs, Redisson)
- **Architecture & Security:** Hexagonal Architecture, ArchUnit, JWT (`HS256`) + Rotating Refresh Tokens, Argon2id, HMAC-TOTP QR, Idempotency Keys, Transactional Outbox
- **Testing & Tooling:** JUnit 5, Vitest, Playwright E2E, OpenAPI 3, Spotless, ESLint
