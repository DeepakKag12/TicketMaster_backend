# PERMANENT RULES

1. Phases and scope

1 Foundation, Auth, Catalog and Discovery | 2 Seat Map, Holds, Concurrency and Live Sync | 3 Waiting Room, Anti-Scalping, Pricing, Fees and Promos | 4 Checkout, Payments, Notifications, QR Tickets, Refunds, Transfer and Resale | 5 Organizer Studio, Gate Scanner, RBAC and Audit, Proof and Polish. Do not add features beyond these prompts. Out of scope: SMS/push, wallet passes, ML recommendations, multi-language.

2. Skills and the reverse-engineering protocol (per feature, in order)

Four skills apply throughout: RE-SKILL (reverse engineering of public Ticketmaster/BookMyShow behavior), MW-SKILL (modern web and API best practice), SOLID-SKILL (SOLID, DRY, KISS, YAGNI review), UI-SKILL (design system, accessibility, responsive quality). The RE-SKILL is mandatory for EVERY feature in EVERY phase. Each phase prompt opens with an RE-SKILL GATE table listing the features and what to reverse-engineer. Do not write code for a feature until its RE doc and design doc exist. The steps below are the RE-SKILL: a. OBSERVE how Ticketmaster solves it using only public information (public pages, public docs, the Discovery API docs, public engineering articles, DevTools Network tab on public pages for request/response shapes). Use BookMyShow public pages for UI layout only. If you cannot browse, use documented knowledge and mark it as assumption. b. DOCUMENT in docs/re/<feature>.md (about one page): flow, states, inferred data model/endpoints, rules, edge cases, failure handling, and a "verified vs assumed" list. c. DESIGN in docs/design/<feature>.md: interfaces, classes, responsibilities, SOLID mapping, trade-offs. d. IMPLEMENT. Update docs/api/openapi.yaml FIRST for any API change (hand-maintained, source of truth); frontend types are generated from it (npm run api:types, openapi-typescript). e. VERIFY: tests that actually run, SOLID review, UI review. Limits: do NOT copy Ticketmaster or BookMyShow source code, assets, logos, images, fonts, exact brand colors, or copy text. Do not bypass authentication, CAPTCHAs, or rate limits; do not scrape private/user data. Use the Discovery API only with my own key within its terms, or generated seed data. Everything shipped is original.

3. Backend stack and architecture

Java 21; Spring Boot 3.3+; Maven; Spring Web MVC; Spring Security (stateless JWT via Nimbus, Argon2 password hashing with BouncyCastle); Bean Validation; Spring Data JPA/Hibernate for simple CRUD and native SQL (JdbcTemplate / native @Query) for hot paths (seat state transitions, FOR UPDATE SKIP LOCKED, atomic counters, full-text search); Flyway SQL migrations only (ddl-auto=validate); PostgreSQL; Redis via Spring Data Redis (Lettuce) with Redisson for locks; Bucket4j (Redis) or a custom Redis limiter for rate limiting; JobRunr for background jobs (retries with backoff; the failed-jobs state is the dead-letter queue); Spring WebSocket (STOMP/SockJS) with Redis Pub/Sub relay; Spring Mail + Thymeleaf; springdoc-openapi; Actuator + Micrometer; Logback JSON with MDC request IDs; ZXing (QR); OpenPDF; Stripe Java SDK; ArchUnit; Testcontainers; JUnit 5, AssertJ, Mockito, MockMvc; k6. Package structure (hexagonal), base package com.showpass:

domain/ entities, value objects (Money, SeatRef, OrderNumber), domain exceptions, ports (interfaces)
application/ usecase/<module>, service, dto, policy
infrastructure/ persistence, redis, jobs, payments, email, realtime, search, storage, security, config
interfaces/ rest (controllers, advice, request/response records), ws ArchUnit tests fail the build if domain imports infrastructure/interfaces or application imports interfaces. Every top-level package gets a short README.md. Transactions live on application use cases, never controllers.
4. Frontend stack

React + Vite + TypeScript strict; Tailwind; shadcn/ui + Radix; TanStack Query; Zustand; React Hook Form + Zod; Framer Motion; Leaflet + OpenStreetMap (no API key); @stomp/stompjs; qrcode.react; recharts; Vitest + Testing Library; Playwright. Structure: src/app (router, providers, layouts), src/features/<feature>/{components,hooks,api,types}, src/components/ui, src/components/layout, src/lib, src/stores, src/pages (route components only). Components render; hooks hold logic.

5. Data and API rules
Money = integer minor units (bigint, paise) plus a currency column; never float/double. All timestamps timestamptz UTC (Instant); venues store a timezone for display. Enums for statuses. Foreign keys and indexes for every query path. No manual DB edits.
Seed data is never in a Flyway migration. Seeding is a Spring ApplicationRunner under profile seed (idempotent), run by ./scripts/seed.sh.
Search: PostgreSQL full-text (weighted tsvector) + pg_trgm typo tolerance, GIN indexes, behind a SearchEngine port.
Concurrency: PostgreSQL is the source of truth. Seat integrity is enforced in the database (conditional UPDATE ... WHERE status='AVAILABLE', unique/partial-unique constraints, FOR UPDATE SKIP LOCKED, atomic counters for GA). Redis locks and queues are a speed layer and never the only guard; the system stays correct if Redis is flushed.
Every write that reserves inventory or moves money requires an Idempotency-Key header (replay returns the original response; same key with a different body returns 422).
REST under /api/v1; cursor pagination; errors as RFC 7807 ProblemDetail with stable error codes; X-Request-Id on all responses; Bean Validation on every input.
Reliability: transactional outbox for emails and real-time events; JobRunr retries with exponential backoff; graceful shutdown; /actuator/health plus /health and /ready aliases.
6. Security

Argon2 hashing; short-lived JWT access token + rotating refresh token (hashed in DB, reuse detection) in httpOnly/Secure/SameSite cookie; Redis-backed login rate limiting and lockout; no user enumeration in auth errors; CORS limited to APP_FRONTEND_BASE_URL; security headers; parameterized queries only; never store raw card data; never log secrets or tokens; ownership checks on every resource; OWASP Top 10 review in Phase 5.

7. SOLID rules (record a checklist in each design doc)

S: thin controllers, logic in use cases, data access in repositories/adapters. O: Strategy/Factory wherever behavior varies (payment, pricing, fees, seat selection, notification, search, token signing, refund policy), chosen by Spring configuration so new variants need no edits to core code. L: every implementation honors its contract; the SAME abstract contract test runs against each (e.g. Mock and Stripe payment gateways). I: small interfaces (SeatLockManager, SeatInventory, TicketIssuer, NotificationSender, TokenSigner, QueueStore, RealtimePublisher, Authorizer, Clock, PaymentGateway, PricingStrategy). D: constructor injection only; domain never imports infrastructure. Also DRY, KISS, YAGNI: patterns only where real variation exists.

8. UI direction (BookMyShow-style structure, ORIGINAL look)
Light mode first, with a designed dark mode. Dark navy header, light gray page background, white cards, ONE vibrant primary accent of your own choosing (do NOT use BookMyShow's exact color) for main CTAs, green for selected seats/success. 8px grid, max width about 1280px, 12-16px card radius, subtle borders, light shadows. Inter or Geist, max two families; Lucide icons only. Original or license-free images (generated gradient posters are fine); never platform assets.
Motion 150-250ms ease-out; skeletons matching final layouts (no page spinners); countdown pulse in the final minute; optimistic favorites; respect prefers-reduced-motion.
Every screen has designed loading, empty, error, and success states. Short friendly copy, no lorem ipsum.
Shell: two-tier sticky header (logo, wide centered search with grouped suggestions, city selector, sign-in/avatar menu; category bar below), mobile compact header + bottom tab bar + bottom sheets, dark footer, city picker modal on first visit (persisted, filters content).
India-first: currency ₹ via Intl.NumberFormat("en-IN"), dates like "Sat, 14 Dec", 12-hour time, Indian cities/venues/events in seed data.
Use shadcn/Radix (and 21st.dev components if the MCP is available) for generic chrome; restyle to our tokens, remove unused variants, and log every external component in UI-SOURCES.md. Build ourselves: seat map, hold timer, rotating QR, waiting-room UI, scanner.
Quality bar: responsive at 360px, 768px, 1280px; WCAG 2.2 AA contrast; visible focus rings; keyboard-navigable seat map with ARIA; Lighthouse 90+ on key pages.
UI review at the end of each phase (record in UI-STATE.md): spacing on 8px grid; one accent only for key actions; clear type hierarchy; all states designed; no horizontal scroll at 360px; dark mode checked; every screen matches the shared shell; nothing cluttered or decorative without purpose. If you can open a browser, screenshot finished screens at 360px and 1280px.
9. Environment policy
.env.example (committed) and .env (git-ignored) in BOTH repos with the variables defined in PHASE 1, a comment above every variable saying what it is and where to get the real value. Never commit real secrets.
Backend reads env via application.yml placeholders and typed @ConfigurationProperties + @Validated classes; fail fast at startup with a readable list of missing/invalid variables; in prod profile reject values containing REPLACE_ME/replace_with. Provide ./scripts/env-check.sh printing OK / OPTIONAL-DISABLED / MISSING per variable.
The app must run end to end on placeholders: local Docker Postgres and Redis, PAYMENT_PROVIDER=MOCK, console email. Stripe, SMTP, Google, and Discovery import stay disabled (clear log/UI message) until real values exist. Frontend variables are public: never put secrets there.
10. Quality and definition of done

Conventional commits; Spotless (google-java-format) for Java, ESLint + Prettier for TS, enforced in CI (GitHub Actions in both repos). No dead code, no TODO stubs for core logic, files over about 300 lines split, Javadoc/JSDoc on public use cases and interfaces. A feature is done only when: code committed on the phase branch, RE and design docs written, API in openapi.yaml, tests written AND run with output shown, UI states designed, SOLID and UI reviews recorded, docs updated. Never claim something is done or tested unless it actually ran and passed.

RESUME (after any reset or new chat)
Read AGENTS.md, then backend/docs/CONTEXT.md, backend/PROJECT_STATE.md, DECISIONS.md, INTERFACES.md and frontend/docs/UI-STATE.md, UI-SOURCES.md.
Run git log -20, git status, git branch in BOTH repos.
Reply with: current phase, branch in each repo, features done, feature in progress, uncommitted work, next 3 steps.
Fix any mismatch between PROJECT_STATE.md and the real code, then continue from the next step. Do not start a new phase unless I sent START PHASE n.
CONTINUE (agent stopped mid-phase)

CONTINUE the current phase from PROJECT_STATE.md. Do not restart finished features. Finish the in-progress feature through its remaining protocol steps, update docs, commit, move on. When the phase is complete, run the acceptance checklist and send the PHASE REPORT.
