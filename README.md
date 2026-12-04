# ShowPass Backend API

Production-grade Indian event ticketing showcase engineered in **Java 21**, **Spring Boot 3.3**, **PostgreSQL 16**, and **Redis 7**, following strict hexagonal boundaries enforced by ArchUnit.

## 3-Command Quick Start

```bash
cp .env.example .env && ./scripts/env-check.sh
docker compose up -d --build
./scripts/seed.sh
```

- **API Base:** `http://localhost:8080/api/v1`
- **Health & Readiness:** `http://localhost:8080/health` and `http://localhost:8080/ready`
- **OpenAPI / Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **Mailpit Email Inbox:** `http://localhost:8025`

## Seeded Demo Accounts

All seeded demo accounts use the password defined by `DEMO_PASSWORD` in `.env` (`.env.example` default: `Demo@12345`):

| Role | Email | Capabilities |
| :--- | :--- | :--- |
| `USER` | `user@showpass.dev` | Discovery, waiting room, seat holds, checkout, rotating QR, transfer, resale |
| `ORGANIZER` | `organizer@showpass.dev` | All fan features + `/api/v1/organizer/*` (events, venues, presales, staff, analytics, CSV) |
| `SCANNER` | `scanner@showpass.dev` | Gate QR verification & offline check-in manifest (`/api/v1/gate/*`) for assigned events |
| `ADMIN` | `admin@showpass.dev` | Full platform + `/api/v1/admin/*` (organizer approval, moderation, audit logs) |

## Testing & Verification

```bash
./mvnw -B spotless:check test          # Unit + ArchUnit tests
./mvnw -B verify                       # Full suite including Testcontainers ITs
./scripts/env-check.sh                 # Validate required environment config
```

## Architecture, Reverse-Engineering & Portfolio Docs

- Architecture & ports: [docs/architecture.md](docs/architecture.md), [docs/INTERFACES.md](docs/INTERFACES.md), [docs/erd.md](docs/erd.md)
- Permissions & decisions: [docs/permissions.md](docs/permissions.md), [docs/DECISIONS.md](docs/DECISIONS.md)
- Feature RE & Design specs: [docs/re/](docs/re/) and [docs/design/](docs/design/)
- Portfolio & Operations: [docs/FEATURES.md](docs/FEATURES.md), [docs/ENV-SETUP.md](docs/ENV-SETUP.md), [docs/interview-notes.md](docs/interview-notes.md), [docs/resume-and-pitch.md](docs/resume-and-pitch.md)
- OpenAPI 3.1 contract: [docs/api/openapi.yaml](docs/api/openapi.yaml)
