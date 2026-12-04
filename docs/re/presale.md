# Reverse-Engineering Study: Presale & On-Sale Stages

## Scope & Guardrails
Observed from public Ticketmaster/BookMyShow presale and on-sale countdown flows (fan-club presales, cardholder presales, general on-sale countdowns).

## Verified Public Concepts
1. **Countdown Before On-Sale:** When an event's `on_sale_at` (or active presale stage) is in the future, the event/showtime page displays a live countdown timer and disables general seat selection until the window opens.
2. **Staged Windows:** Major events open in sequential or overlapping stages: e.g., `Fan Club Presale` -> `Partner Card Presale` -> `General On-Sale`.
3. **Presale Code Entry:** Entering an access code unlocks seat selection during a `CODE` presale window. Invalid, expired, or exhausted codes show immediate inline error feedback.
4. **Per-Stage Ticket Limits:** Presales frequently enforce a tighter per-account ticket cap (e.g., 2 or 4 tickets) than general on-sale (e.g., 6 or 8 tickets).

## Assumed / Inferred Architecture
- **`presale_stages` Table:** Stores `event_id`, `name`, `stage_type` (`CODE` | `ELIGIBILITY` | `GENERAL`), `starts_at`, `ends_at`, `ticket_limit_override`, and `sort_order`.
- **`presale_codes` & `presale_redemptions`:** Codes can be single-use or multi-use (`max_uses`, `uses_count`) with per-user redemption tracking so a fan cannot reuse a single-use code or bypass the stage cap.
- **Hold Enforcement:** `AcquireHoldUseCase` checks active stages for the event: if `now` is before general `on_sale_at` and no active presale stage is unlocked via a valid `presaleCode`, the request is rejected with `403 PRESALE_REQUIRED` / `409 ON_SALE_NOT_STARTED`.
- **Seat Lock Allocation:** Stage ticket limits override `events.max_tickets_per_user` during that window.
