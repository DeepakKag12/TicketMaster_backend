# ShowPass Environment Setup Guide

## 1. Prerequisites
- **Java 21** (`java -version`)
- **Docker Desktop / Docker Engine** with Docker Compose (`docker compose version`)
- **Node.js 20+** (`node -v`, `npm -v`)
- **Apache Maven** or the included Maven Wrapper (`./mvnw` / `mvnw.cmd`)

## 2. Running Locally with `.env` (Zero External Keys Required)
1. Copy `.env.example` to `.env` in both `backend/` and `frontend/`.
2. Validate backend configuration:
   ```bash
   cd backend
   ./scripts/env-check.sh
   ```
3. Start PostgreSQL 16, Redis 7, and Mailpit (or full API stack):
   ```bash
   docker compose up -d postgres redis mailpit
   ./mvnw spring-boot:run
   ```
   Spring Boot automatically imports `optional:file:.env[.properties]` configured in `src/main/resources/application.yml`, so both terminal (`./mvnw spring-boot:run`) and IDE Run Configurations load `.env` automatically without extra environment-file plugins.

## 3. IntelliJ IDEA / VS Code Tip
- Working directory must be `backend/` so `optional:file:.env[.properties]` resolves `.env`.
- Alternatively, pass env vars explicitly or use an IDE `.env` run configuration pointing to `backend/.env`.

## 4. Optional External Services (Disabled on Placeholders)
- **Google OAuth:** Create a Web OAuth Client ID in Google Cloud Console, add `http://localhost:8080/api/v1/auth/google/callback` to authorized redirect URIs, and fill `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, and `VITE_GOOGLE_CLIENT_ID`.
- **Stripe:** Switch `PAYMENT_PROVIDER=STRIPE`, set `STRIPE_API_KEY`, `VITE_PAYMENT_PUBLIC_KEY`, and `STRIPE_WEBHOOK_SECRET` from `stripe listen --forward-to localhost:8080/api/v1/payments/webhook/stripe`.
- **Email (`mailpit` / `smtp`):** Set `EMAIL_PROVIDER=mailpit` to inspect emails at `http://localhost:8025`, or `EMAIL_PROVIDER=smtp` with Mailtrap/Gmail App Password settings.
- **PostgreSQL / Redis Cloud:** Update `POSTGRES_JDBC_URL`, `POSTGRES_DIRECT_JDBC_URL` (non-pooled for Flyway), and `REDIS_*` (`REDIS_SSL_ENABLED=true` for Upstash).
- **Ticketmaster Discovery / Cloudinary:** Replace `TICKETMASTER_API_KEY` or set `IMAGE_STORAGE=cloudinary` + `CLOUDINARY_URL`.
