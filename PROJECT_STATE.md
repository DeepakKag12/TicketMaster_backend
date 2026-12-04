# ShowPass — Project State

- **Current Phase:** Phase 1 — Foundation, Env, Auth, Catalog and Discovery
- **Backend Branch:** `phase-1-foundation`
- **Frontend Branch:** `phase-1-foundation`

## Done Features
- **Kickoff & Checkpoint 1A:** Environment files, hexagonal scaffolding, ArchUnit, typed validated config, `env-check.sh`, Docker Compose (Postgres 16, Redis 7, Mailpit, API), GitHub Actions CI, `openapi.yaml` skeleton, `INTERFACES.md`, `erd.md`, Frontend Vite/React/TS/Tailwind/Vitest/Playwright smoke.
- **Checkpoint 1B — Schema, Seed & Authentication:**
  - RE + Design docs written for `auth`, `domain-model`, and `roles`.
  - Flyway `V1__core_schema.sql` with `pg_trgm`, weighted `tsvector` triggers & GIN indexes, partial unique index `ux_show_seats_booked` preventing double booking, `audit_logs`, `idempotency_records`, `favorites`, and all JPA entities verified with `ddl-auto=validate`.
  - Idempotent `@Profile("seed")` `CatalogSeeder` + `VenueLayoutGenerator` (`./scripts/seed.sh`): 10 Indian cities, 16 venues (stadium/arena/theatre/GA), 26 attractions, 72 events across 6 categories, 144 showtimes, >19k materialized `show_seats`, generated gradient SVG posters (`/api/v1/assets/posters/{slug}.svg`), and 3 demo accounts.
  - Auth module: `RegisterUserUseCase`, `LoginUseCase` (`AuthStrategy`: Password + Google OAuth), Argon2id password hashing, Nimbus HS256 JWT + rotating SHA-256 refresh cookies with family reuse detection, Redis rate limiting/lockout & JWT revocation, `LogoutUseCase`, `LogoutEverywhereUseCase`, anti-enumeration `PasswordResetUseCase` + `NotificationSender` (`ConsoleNotificationSender` / `SmtpNotificationSender`), `UserProfileUseCase`, and RBAC role boundaries (`/organizer/summary`, `/admin/overview`).

## In-Progress Item
- **Checkpoint 1C:** RE-SKILL & Design docs for `home-feed`, `search`, and `favorites` before implementing Discovery, Search, Redis Caching, and Favorites APIs.

## Exact Next 3 Steps
1. Write RE docs (`re/home-feed.md`, `re/search.md`, `re/favorites.md`) and design docs (`design/home-feed.md`, `design/search.md`, `design/favorites.md`).
2. Update `docs/api/openapi.yaml` with Discovery, Home Feed, Search, and Favorites contracts.
3. Implement Discovery, `FeedSectionProvider` shelves, `SearchEngine` (`tsvector` + `pg_trgm`), Redis read-through caching, Favorites/Follows, tests, and commit Checkpoint 1C.

## Redis Keys & Prefixes
| Key / Pattern | Purpose | TTL |
| :--- | :--- | :--- |
| `auth:rl:ip:<ip>` | Login IP request rate-limit counter | `RATE_LIMIT_WINDOW_SECONDS` (60s) |
| `auth:lockout:<emailSha256>` | Failed password attempt lockout counter (max 5) | 15m |
| `auth:revoked-jti:<jti>` | Individually logged-out JWT ID revocation | Remaining token `exp` |
| `auth:revoked-before:<userId>` | Epoch-ms watermark for `logout-all` / password reset | 2h |

## Open Questions
- None currently.

## Known Issues
- None currently.
