# ShowPass Architecture Overview

> Hexagonal architecture, authentication and security flow, discovery & typo-tolerant search, Redis caching, concurrency groundwork, and observability.

## 1. System Topology (Phase 1)

```text
Browser (React 18 + Vite + Tailwind + Zustand + TanStack Query)
   │ HTTP/JSON (+ HttpOnly Refresh Cookie `showpass_refresh`)
   ▼
Spring Boot 3.3 (Java 21) API (`com.showpass`)
   ├─ SecurityFilterChain: RequestIdFilter -> JwtAuthenticationFilter -> Controllers
   ├─ Postgres 16 (`showpass_db`):
   │    ├─ Flyway V1__core_schema.sql (pg_trgm, pgcrypto, weighted tsvector triggers + GIN)
   │    ├─ JPA / Hibernate (`ddl-auto=validate`) for Auth & Domain aggregates
   │    └─ NamedParameterJdbcTemplate for low-overhead Discovery & Full-Text Search
   ├─ Redis 7 (Redisson + Spring Data Redis):
   │    ├─ `auth:rl:ip:<ip>` IP login rate limit counter
   │    ├─ `auth:lockout:<emailSha256>` Failed login lockout counter (max 5 / 15m)
   │    ├─ `auth:revoked-jti:<jti>` Revoked JWT access token tracking
   │    ├─ `auth:revoked-before:<userId>` Bulk revocation watermark (`logout-all` & reset)
   │    └─ Spring Cache (`home-feed`, `events-list`, `event-detail`, `cities-list`)
   └─ Mailpit SMTP (local dev inbox on http://localhost:8025)
```

## 2. Hexagonal Package Boundaries (Enforced via ArchUnit)

`ArchitectureTest` strictly enforces layer dependencies across `com.showpass`:

- **`domain`**: Pure Java models (`CatalogModels`, `UserRole`, `EventCategory`, `EventStatus`), value objects (`Money`), exceptions (`DomainException`, `UnauthorizedException`), and port interfaces (`AuthStrategy`, `Authorizer`, `CatalogReadPort`, `Clock`, `DependencyProbe`, `FavoriteStore`, `FeedSectionProvider`, `NotificationSender`, `PasswordHasher`, `RateLimiter`, `SearchEngine`, `TokenRevocationStore`, `TokenSigner`, `AuditLogger`, etc.). **Zero dependencies on Spring Web, JPA, or infrastructure.**
- **`application`**: Orchestrating use cases (`LoginUseCase`, `RegisterUseCase`, `RefreshTokenUseCase`, `HomeFeedUseCase`, `BrowseEventsUseCase`, `SearchCatalogUseCase`, `FavoritesUseCase`, `GetEventDetailUseCase`, `GetAttractionDetailUseCase`, `GetVenueDetailUseCase`, etc.). Depends only on `domain`.
- **`infrastructure`**: Spring Security, Nimbus JWT (`HS256`), Argon2id (`BouncyCastle`), PostgreSQL adapters (`JdbcCatalogReadAdapter`, `PostgresFtsSearchEngine`, `JdbcFavoriteStoreAdapter`, JPA stores), Redis cache & revocation adapters, SMTP / console mailers, `EnvironmentStartupValidator`, and idempotent `@Profile("seed")` `CatalogSeeder`.
- **`interfaces`**: Versioned REST controllers (`/api/v1/...`), RFC 7807 `ProblemDetail` exception handler (`GlobalExceptionHandler`), `HealthController` (`/health`, `/ready`), and SVG artwork generator (`PosterAssetController`).

## 3. Authentication & Security Design

1. **Dual-Token Model**: Short-lived stateless JWT access tokens (900s default, signed with `NimbusJwtTokenSigner`, containing `sub`, `role`, `jti`, `iat`, `exp`) paired with opaque rotating refresh tokens stored in PostgreSQL as **SHA-256 hashes** and transported via `HttpOnly` SameSite cookies (`showpass_refresh`).
2. **Reuse Detection**: Presenting an already-rotated refresh token triggers immediate revocation of the entire token family, clears cookies, writes an append-only row in `audit_logs`, and returns `401 TOKEN_REUSE_DETECTED` (`noRollbackFor = UnauthorizedException.class` guarantees the revocation commits).
3. **Enumeration-Safe Endpoints**: Forgot-password and generic authentication errors return neutral messages without leaking email existence.
4. **Revocation + Rate Limiting**: `RedisRateLimiter` guards IP-level login bursts, `auth:lockout:<sha256>` throttles repeated credential failures, and `RedisTokenRevocationStore` invalidates logged-out JWT JTIs and `logout-all` watermarks before JWT expiry.

## 4. Discovery, Search & Caching Strategy

- **Home Shelves (`FeedSectionProvider`)**: Ordered pluggable beans (`RecommendedFeedProvider`, `TrendingFeedProvider`, `ThisWeekendFeedProvider`, plus category shelves) compose city-personalized BookMyShow-style carousels without controller branching.
- **Full-Text + Typo-Tolerant Search (`PostgresFtsSearchEngine`)**: Combines PostgreSQL weighted `tsvector` (`events_search_tsv`) ranking (`websearch_to_tsquery` + `prefix` matching) with `pg_trgm` `word_similarity` and attraction `similarity` so misspellings like `"coldplya"` reliably surface `"Coldplay"`.
- **Read-Through Caching (`CacheConfig`)**: Per-cache typed `Jackson2JsonRedisSerializer` instances serialize Java `record` payloads cleanly into JSON across `home-feed` (2m), `events-list` (60s), `event-detail` (2m), and `cities-list` (15m), invalidated via `CatalogCacheInvalidator`.

## 5. Seed & Seat Concurrency Groundwork

- `V1__core_schema.sql` pre-creates `show_seats` with partial unique index `ux_show_seats_booked` (`WHERE status IN ('HELD', 'BOOKED')`) and `idempotency_records`, laying the database invariant foundation for Phase 2 double-booking prevention.
- `./scripts/seed.sh` boots the `seed` profile idempotently to populate 10 Indian cities, 16 venues (e.g., DY Patil Stadium Mumbai, Narendra Modi Stadium Ahmedabad, Chinnaswamy Bengaluru, Prithvi Theatre), 26 attractions, 72 events, 144 showtimes, >19,000 materialized `show_seats`, original gradient SVG posters, and 3 demo accounts (`user`, `organizer`, `admin`).
