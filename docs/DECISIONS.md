# Architecture Decisions & Assumptions

> Record every architectural choice, trade-off, and reasonable assumption made during ShowPass development.

| ID | Date | Phase | Decision / Assumption | Rationale |
| :--- | :--- | :--- | :--- | :--- |
| ADR-000 | 2026-12-04 | Kickoff | Initialized dual-repo structure (`backend` + `frontend`) on `phase-1-foundation`. | Follows ShowPass delivery protocol. |
| ADR-001 | 2026-12-04 | Phase 1A | Chose Electric Indigo (`#4F46E5` light / `#6366F1` dark) paired with `#0F172A` navy header and `#16A34A` emerald success/seats. | Original high-contrast palette (WCAG AA > 4.5:1 on white), distinct from BookMyShow's pink/red. |
| ADR-002 | 2026-12-04 | Phase 1A | Added `RedisConfig` `BeanPostProcessor` normalizing blank `RedisProperties` username/password to `null`. | Empty `REDIS_USERNAME=` / `REDIS_PASSWORD=` in `.env` otherwise causes Redisson to send `AUTH ""` and fail with `WRONGPASS` on passwordless local Redis. |
| ADR-003 | 2026-12-04 | Phase 1A | Pinned `testcontainers.version` to `1.21.3` and `docker-java.properties` `api.version=1.44`. | Docker Desktop 4.101 / Engine 29.10 rejects legacy Docker API `1.32` requests (`MinAPI=1.40`). |
| ADR-004 | 2026-12-04 | Phase 1A | Delegated Spring Security `AuthenticationEntryPoint` and `AccessDeniedHandler` to `HandlerExceptionResolver`. | Avoids duplicating RFC 7807 `ProblemDetail` construction across security filters and `GlobalExceptionHandler`. |
