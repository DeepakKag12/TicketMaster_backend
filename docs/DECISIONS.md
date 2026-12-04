# Architecture Decisions & Assumptions

> Record every architectural choice, trade-off, and reasonable assumption made during ShowPass development.

| ID | Date | Phase | Decision / Assumption | Rationale |
| :--- | :--- | :--- | :--- | :--- |
| ADR-000 | 2026-12-04 | Kickoff | Initialized dual-repo structure (`backend` + `frontend`) on `phase-1-foundation`. | Follows ShowPass delivery protocol. |
| ADR-001 | 2026-12-04 | Phase 1A | Chose Electric Indigo (`#4F46E5` light / `#6366F1` dark) paired with `#0F172A` navy header and `#16A34A` emerald success/seats. | Original high-contrast palette (WCAG AA > 4.5:1 on white), distinct from BookMyShow's pink/red. |
| ADR-002 | 2026-12-04 | Phase 1A | Added `RedisConfig` `BeanPostProcessor` normalizing blank `RedisProperties` username/password to `null`. | Empty `REDIS_USERNAME=` / `REDIS_PASSWORD=` in `.env` otherwise causes Redisson to send `AUTH ""` and fail with `WRONGPASS` on passwordless local Redis. |
| ADR-003 | 2026-12-04 | Phase 1A | Pinned `testcontainers.version` to `1.21.3` and `docker-java.properties` `api.version=1.44`. | Docker Desktop 4.101 / Engine 29.10 rejects legacy Docker API `1.32` requests (`MinAPI=1.40`). |
| ADR-004 | 2026-12-04 | Phase 1A | Delegated Spring Security `AuthenticationEntryPoint` and `AccessDeniedHandler` to `HandlerExceptionResolver`. | Avoids duplicating RFC 7807 `ProblemDetail` construction across security filters and `GlobalExceptionHandler`. |
| ADR-005 | 2026-12-04 | Phase 1B | Used `VARCHAR(255)` + unique `LOWER(email)` functional index instead of PostgreSQL `citext` extension column. | Keeps Hibernate 6 `ddl-auto=validate` clean without custom dialect type contributors while preserving case-insensitive uniqueness. |
| ADR-006 | 2026-12-04 | Phase 1B | Added `noRollbackFor = UnauthorizedException.class` / `DomainException.class` on `RefreshTokenUseCase` and `LoginUseCase`. | Ensures family-wide refresh token revocation and security audit log writes commit even when throwing `401 TOKEN_REUSE_DETECTED`. |
| ADR-007 | 2026-12-04 | Phase 1B | Served original gradient SVG posters via `/api/v1/assets/posters/{slug}.svg` instead of external image URLs. | Zero external copyright/network dependency while rendering crisp gradient artwork across all 72 seeded events and 26 attractions. |
| ADR-008 | 2026-12-04 | Phase 1C | Configured per-cache typed `Jackson2JsonRedisSerializer` in `CacheConfig` instead of Jackson `DefaultTyping`. | Java `record`s (`HomeFeed`, `EventDetail`, `CursorPage`) and `List.of()` serialize cleanly into readable Redis JSON without `@class` polymorphism conflicts. |
| ADR-009 | 2026-12-04 | Phase 1C | Combined PostgreSQL `tsvector` + `word_similarity` + attraction `similarity` in `PostgresFtsSearchEngine`. | Long titles (e.g., `"Coldplay — Music of the Spheres India Tour"`) dilute full-string trigram `similarity`; `word_similarity` + attraction `similarity` ensures `"coldplya"` matches Coldplay cleanly. |
