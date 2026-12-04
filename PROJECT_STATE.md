# ShowPass — Project State

- **Current Phase:** Phase 1 — Foundation, Env, Auth, Catalog and Discovery
- **Backend Branch:** `phase-1-foundation`
- **Frontend Branch:** `phase-1-foundation`

## Done Features
- **Kickoff:** `CONTEXT.md` (verbatim permanent rules), doc templates, `AGENTS.md`, `phase-1-foundation` branches
- **Checkpoint 1A — Scaffolding, Env, Docker & CI:**
  - `.env` (git-ignored) + `.env.example` (documented) in both repos + `./scripts/env-check.sh`
  - Hexagonal Spring Boot 3.3.8 / Java 21 skeleton (`domain`, `application`, `infrastructure`, `interfaces`) with `README.md` per top-level package and ArchUnit tests
  - Typed `@ConfigurationProperties` + fail-fast `EnvironmentStartupValidator` + `MissingConfigurationFailureAnalyzer`
  - Logback JSON + `X-Request-Id` MDC filter + RFC 7807 `ProblemDetail` global exception handler
  - `/health`, `/ready` (Postgres + Redis probes), `/actuator/health`, graceful shutdown, Springdoc OpenAPI, Spotless
  - Multi-stage non-root `Dockerfile` + `docker-compose.yml` (Postgres 16, Redis 7, Mailpit, API)
  - Frontend Vite + React + TS strict + Tailwind + shadcn/Radix baseline + TanStack Query + Zustand + RHF/Zod + Router + `api:types` + ESLint/Prettier/Husky + Vitest + Playwright smoke
  - GitHub Actions CI workflows in both repos
  - Full planned `openapi.yaml` skeleton, `INTERFACES.md`, and Mermaid `erd.md`

## In-Progress Item
- **Checkpoint 1B:** RE-SKILL docs (`re/auth.md`, `re/domain-model.md`) & Design docs (`design/auth.md`, `design/domain-model.md`) before schema/seed/auth implementation.

## Exact Next 3 Steps
1. Execute RE-SKILL and design docs for `auth` and `domain-model` (`docs/re/auth.md`, `docs/re/domain-model.md`, `docs/design/auth.md`, `docs/design/domain-model.md`).
2. Implement `V1__core_schema.sql` Flyway migration, JPA/native adapters, and idempotent `seed` profile runner (`./scripts/seed.sh`).
3. Implement Auth module (`AuthStrategy`, Argon2, Nimbus JWT + rotating refresh cookie with reuse detection, Redis rate limiter, reset password, tests) and commit Checkpoint 1B.

## Redis Keys & Prefixes
_None active yet in runtime (planned auth/cache prefixes documented in Checkpoint 1B/1C)._

## Open Questions
- None currently.

## Known Issues
- None currently.
