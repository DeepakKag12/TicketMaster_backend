# Design: Presale & On-Sale Stages

## Goals
Support staged on-sale windows (`CODE`, `ELIGIBILITY`, `GENERAL`) with live countdowns before general on-sale, presale code creation/validation, per-stage ticket limits, and atomic redemption tracking.

## Schema (`V5__organizer_presale.sql`)
- `presale_stages (id PK, event_id FK, name, stage_type CHECK ('CODE','ELIGIBILITY','GENERAL'), starts_at, ends_at, ticket_limit_override, sort_order, created_at)`
- `presale_codes (id PK, stage_id FK, code UNIQUE, max_uses, uses_count, per_user_limit, created_at)`
- `presale_redemptions (id PK, code_id FK, user_id FK, hold_token, tickets_count, created_at)`

## Application Flow
1. **Stage Discovery (`GET /api/v1/events/{slugOrId}/sale-status`):** Returns current sale state (`UPCOMING`, `PRESALE_ACTIVE`, `GENERAL_ON_SALE`, `ENDED`), next milestone timestamp (for countdown), and active presale stage metadata (without leaking codes).
2. **Presale Code Validation (`POST /api/v1/events/{eventId}/presale/validate`):** Validates code against active `presale_stages` window (`starts_at <= NOW() <= ends_at`), `uses_count < max_uses`, and per-user redemption count; returns unlocked `stageId`, `stageName`, and `ticketLimitOverride`.
3. **Hold Gate (`AcquireHoldUseCase`):**
   - Checks active presale/on-sale window for the event.
   - If general `on_sale_at > NOW()`, requires a valid `presaleCode` in `AcquireHoldRequest` matching an active `CODE` stage; atomically increments `presale_codes.uses_count` and records `presale_redemptions` inside the hold transaction.
   - Enforces `min(event.maxTicketsPerUser, stage.ticketLimitOverride)` when `ticketLimitOverride` is set.
4. **Organizer Management:**
   - `GET /api/v1/organizer/events/{eventId}/presales`
   - `POST /api/v1/organizer/events/{eventId}/presales` (create stage + optional batch of codes)
