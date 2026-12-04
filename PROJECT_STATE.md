# ShowPass — Project State

- **Current Phase:** Phase 1 Complete — Ready for Phase 2 (`START PHASE 2`)
- **Backend Branch:** `phase-1-foundation` (tagged `phase-1-complete`)
- **Frontend Branch:** `phase-1-foundation` (tagged `phase-1-complete`)

## Done Features (Phase 1)
- **Kickoff & Checkpoint 1A:** Environment files, hexagonal scaffolding, ArchUnit, typed validated config (`EnvironmentStartupValidator` + `MissingConfigurationFailureAnalyzer`), `env-check.sh`, Docker Compose (Postgres 16, Redis 7, Mailpit, API), GitHub Actions CI, `openapi.yaml`, `INTERFACES.md`, `erd.md`, Frontend Vite/React/TS/Tailwind/Vitest/Playwright smoke.
- **Checkpoint 1B — Schema, Seed & Authentication:**
  - RE + Design docs (`re/auth.md`, `re/domain-model.md`, `re/roles.md`, `design/auth.md`, `design/domain-model.md`, `design/roles.md`).
  - Flyway `V1__core_schema.sql` (`pg_trgm`, `tsvector` GIN triggers, `ux_show_seats_booked` partial unique index, `favorites`, `audit_logs`, `idempotency_records`) + `ddl-auto=validate`.
  - Idempotent `@Profile("seed")` `CatalogSeeder` (`./scripts/seed.sh`): 10 Indian cities, 16 venues, 26 attractions, 72 events, 144 showtimes, 21,726 materialized `show_seats`, original SVG posters, 3 demo users (`user@showpass.dev`, `organizer@showpass.dev`, `admin@showpass.dev`).
  - Auth (`Argon2id`, Nimbus JWT + rotating SHA-256 refresh cookies with reuse detection, Redis rate limiting/lockout & revocation, `AuthStrategy` for Password & Google OAuth, `NotificationSender`, RBAC endpoints).
- **Checkpoint 1C — Discovery APIs, Search, Caching & Favorites:**
  - RE + Design docs (`re/home-feed.md`, `re/search.md`, `re/event-pages.md`, `re/favorites.md`, `design/home-feed.md`, `design/search.md`, `design/event-pages.md`, `design/favorites.md`).
  - `FeedSectionProvider` extensible shelf architecture powering `GET /api/v1/home?city=`.
  - `GET /api/v1/cities`, `/api/v1/events` (filters, sort, cursor pagination), `/api/v1/events/{slug}`, `/api/v1/attractions/{slug}`, `/api/v1/venues/{slug}`.
  - `SearchEngine` (`PostgresFtsSearchEngine` with weighted `tsvector` + `pg_trgm` typo tolerance, verified `"coldplya"` -> `Coldplay`) for `/api/v1/search/suggest`, `/search/events`, `/search/attractions`, `/search/venues`.
  - Spring Cache + Redis read-through caching (`CacheConfig`) and `CatalogCacheInvalidator`.
  - Polymorphic `FavoritesUseCase` (`/api/v1/favorites` + `/api/v1/favorites/{targetType}/{targetId}`).
- **Checkpoint 1D — Frontend Shell, Design System & Discovery UI:**
  - Modern Web Guidance-backed design system (`#0F172A` navy header, `#4F46E5`/`#6366F1` Electric Indigo accent, native `<dialog>` modals/sheets, light/dark toggle, `Plus Jakarta Sans` + `Inter`).
  - Sticky two-tier header with live debounced `HeaderSearchBar` (Events/Artists/Venues groups), `CityPickerModal`, mobile bottom navigation bar, and `AuthModal` (Sign In, Register with password strength meter, Forgot Password, Demo quick-fill).
  - Pages: `HomePage`, `ExplorePage` (URL-synced filters + mobile `Sheet` + quick date chips + tabs), `EventDetailPage` (`StatusBanner`, ticket-limit notice, `DatePill` showtime strip, venue slots, Leaflet `VenueMap`, Open Graph tags), `AttractionDetailPage`, `VenueDetailPage`, `FavoritesPage`, `AccountPage`, `ResetPasswordPage`, `OrganizerPlaceholderPage`, `AdminPlaceholderPage`, `ShowtimeSeatsPlaceholderPage`, `ResalePlaceholderPage`, `DevUiPage`, `NotFoundPage`.
  - Fixed `Button asChild` Radix `<Slot>` multi-child bug, `PosterAssetController` SVG template `%` escaping (`500` -> `200 OK`), `CatalogSeeder` transaction-commit ordering before `System.exit`, and non-blocking `CityPickerModal` initial state.

## In-Progress Item
- None — awaiting `START PHASE 2`.

## Exact Next 3 Steps (Phase 2 Kickoff)
1. Wait for `START PHASE 2` prompt from user.
2. Read `backend/docs/CONTEXT.md`, `backend/PROJECT_STATE.md`, `backend/docs/DECISIONS.md`, `backend/docs/INTERFACES.md`, `frontend/docs/UI-STATE.md`, and `frontend/docs/UI-SOURCES.md`.
3. Create branch `phase-2-seat-holds` from `phase-1-foundation` (or follow prompt branching instructions) and author Phase 2 RE + Design docs before coding seat map, Redis/PostgreSQL holds, concurrency tests, and STOMP live sync.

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
- None currently. Local PostgreSQL, Redis, Mailpit, and Docker `api` run cleanly with placeholder/mock external provider keys (`Google OAuth` and `Cloudinary`/`Stripe` disabled until real keys supplied).
