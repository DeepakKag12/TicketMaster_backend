# ShowPass — Environment Setup & Runbook

## Prerequisites
- Java 21+, Node.js 20+, Docker Desktop (Postgres 16, Redis 7, Mailpit)

## 1. Start Infrastructure & API (`docker compose`)
```bash
docker compose up -d --build
```
- Backend API: `http://localhost:8080`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Mailpit UI (captured transactional emails): `http://localhost:8025`

## 2. Demo Accounts (Seeded under `--spring.profiles.active=seed`)
All demo accounts share the configured `DEMO_USER_PASSWORD` (default `ShowPass@2026`):
- **Fan (`USER`):** `user@showpass.dev`
- **Organizer (`ORGANIZER`):** `organizer@showpass.dev`
- **Gate Scanner (`SCANNER`):** `scanner@showpass.dev`
- **Platform Admin (`ADMIN`):** `admin@showpass.dev`

## 3. Demo Promo Codes
- `WELCOME10` (10% off up to ₹500 on orders ₹1,000+)
- `EARLYBIRD` (Flat ₹300 off on orders ₹1,500+)
- `SHOWPASS500` (Flat ₹500 off on orders ₹3,000+)
- `EXPIRED20` (Expired — tests validation rejection)

## 4. Verification Commands
- **Backend Unit + ArchUnit + Contract + Testcontainers ITs:**
  `cd backend && ./mvnw -B clean spotless:apply verify`
- **Frontend Format, Lint, Typecheck, Vitest, Build:**
  `cd frontend && npm run format && npm run lint && npm run typecheck && npm test && npm run build`
- **Playwright E2E (requires API + Vite dev server running):**
  `cd frontend && npm run test:e2e`
