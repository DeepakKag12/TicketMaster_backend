# ShowPass — Project State

- **Current Phase:** Phase 1 — Foundation, Env, Auth, Catalog and Discovery
- **Backend Branch:** `phase-1-foundation`
- **Frontend Branch:** `phase-1-foundation`

## Done Features
- **Kickoff & Checkpoint 1A:** Environment files, hexagonal scaffolding, ArchUnit, typed validated config, `env-check.sh`, Docker Compose (Postgres 16, Redis 7, Mailpit, API), GitHub Actions CI, `openapi.yaml` skeleton, `INTERFACES.md`, `erd.md`, Frontend Vite/React/TS/Tailwind/Vitest/Playwright smoke.
- **Checkpoint 1B — Schema, Seed & Authentication:**
  - RE + Design docs (`auth`, `domain-model`, `roles`).
  - Flyway `V1__core_schema.sql` (`pg_trgm`, `tsvector` GIN triggers, `ux_show_seats_booked` partial unique index, `favorites`, `audit_logs`, `idempotency_records`) + `ddl-auto=validate` verified.
  - Idempotent `@Profile("seed")` `CatalogSeeder` (`./scripts/seed.sh`): 10 Indian cities, 16 venues, 26 attractions, 72 events, 144 showtimes, >19k materialized `show_seats`, gradient SVG posters, 3 demo users.
  - Auth (`Argon2id`, Nimbus JWT + rotating SHA-256 refresh cookies with reuse detection, Redis rate limiting/lockout & revocation, `AuthStrategy` for Password & Google OAuth, `NotificationSender`, RBAC role boundaries).
- **Checkpoint 1C — Discovery APIs, Search, Caching & Favorites:**
  - RE + Design docs (`home-feed`, `search`, `event-pages`, `favorites`).
  - `FeedSectionProvider` extensible shelf architecture powering `GET /api/v1/home?city=`.
  - `GET /api/v1/cities`, `/api/v1/events` (filters, sort, cursor pagination), `/api/v1/events/{slug}`, `/api/v1/attractions/{slug}`, `/api/v1/venues/{slug}`.
  - `SearchEngine` (`PostgresFtsSearchEngine` with weighted `tsvector` + `pg_trgm` typo tolerance, verified `"coldplya"` → `Coldplay`) for `/api/v1/search/suggest`, `/search/events`, `/search/attractions`, `/search/venues`.
  - Spring Cache + Redis read-through caching (`CacheConfig`) and explicit `CatalogCacheInvalidator`.
  - Polymorphic `FavoritesUseCase` (`/api/v1/favorites` + `/api/v1/favorites/{targetType}/{targetId}`) with follower counts.

## In-Progress Item
- **Checkpoint 1D:** Frontend BookMyShow-style shell, design system, `/dev/ui`, Home, Search & Filters, Event/Attraction/Venue detail pages, Favorites, Auth modal, Seat map placeholder, Playwright & Vitest tests, UI review.

## Exact Next 3 Steps
1. Consult `modern-web-guidance` for dialogs/modals, forms/validation, responsive navigation, and dates/accessibility, then build design system tokens, base components, and `/dev/ui` style guide.
2. Build the full two-tier sticky header, mobile bottom bar, city picker modal, auth modal (with demo quick-fill), home shelves, search & filter sidebar, event/artist/venue pages, and favorites page.
3. Run Vitest, Playwright (register, search, open event), record UI review in `UI-STATE.md`, commit Checkpoint 1D, complete Phase 1 docs & handoff, tag `phase-1-complete`, and deliver Phase 1 Report.

## Redis Keys & Prefixes
| Key / Pattern | Purpose | TTL |
| :--- | :--- | :--- |
| `auth:rl:ip:<ip>` | Login IP request rate-limit counter | `RATE_LIMIT_WINDOW_SECONDS` (60s) |
| `auth:lockout:<emailSha256>` | Failed password attempt lockout counter (max 5) | 15m |
| `auth:revoked-jti:<jti>` | Individually logged-out JWT ID revocation | Remaining token `exp` |
| `auth:revoked-before:<userId>` | Epoch-ms watermark for `logout-all` / password reset | 2h |
| `showpass:cache:home-feed::<city\|all>` | Cached city-personalized home feed JSON | 2m |
| `showpass:cache:events-list::<queryKey>` | Cached filtered/sorted event browse page | 60s |
| `showpass:cache:event-detail::<slug>` | Cached event detail & venue showtime payload | 2m |
| `showpass:cache:cities-list::all` | Cached active Indian cities list | 15m |

## Open Questions
- None currently.

## Known Issues
- None currently.
