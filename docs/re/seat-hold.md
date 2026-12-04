# RE: Seat Hold & Countdown Timer (`re/seat-hold.md`)

## 1. Public Observation
- **Temporary Exclusive Lock:** Confirming selection creates a server-backed hold (default `SEAT_LOCK_TTL_SECONDS = 600`, i.e., `10:00`), returning a `holdToken` and authoritative UTC `expiresAt`.
- **Visible Countdown Banner:** Displays remaining time (`MM:SS`) synced against server `expiresAt` (not naive local decrement alone, preventing timer drift across backgrounded tabs). In the final 60 seconds, visual urgency intensifies (red/amber pulse).
- **Survival Across Refresh:** Reloading `/showtimes/:showtimeId/seats` or returning from another tab restores the active hold via `GET /api/v1/holds/{holdToken}` (token persisted in `sessionStorage` + URL/store and also returned in `/seat-map` for signed-in callers!).
- **Release & Expiry:**
  - *Explicit Release:* Clicking `"Release seats"` (or leaving/replacing selection intentionally) calls `DELETE /api/v1/holds/{holdToken}`, freeing `show_seats` back to `AVAILABLE` and broadcasting `SEAT_RELEASED` immediately.
  - *Expiry:* When `expiresAt` passes (or the user loses their hold), an `"Expired Hold"` modal informs the fan their seats returned to general sale and offers a button back to the event page (or to re-pick fresh seats).

## 2. Inferred Data Model & Endpoints
- `seat_holds`: `id`, `hold_token` (opaque URL-safe UUID/random token), `user_id`, `showtime_id`, `status` (`ACTIVE`, `RELEASED`, `EXPIRED`, `CONVERTED`), `expires_at`, `created_at`, `updated_at`.
- `hold_items`: `id`, `hold_id`, `show_seat_id` (nullable for GA), `section_id`, `quantity` (`1` for reserved seat, `N` for GA), `unit_price_minor_units`, `currency`.
- Endpoints:
  - `POST /api/v1/showtimes/{showtimeId}/holds` (requires `Idempotency-Key`)
  - `GET /api/v1/holds/{holdToken}` (owner-checked; returns hold details + remaining TTL)
  - `DELETE /api/v1/holds/{holdToken}` (owner-checked; releases active hold)

## 3. Rules, Edge Cases & Failure Handling
- **Replacing a Prior Hold:** If the same user already holds seats for the same showtime and requests a new hold, the backend can atomically release their prior active hold or reject cleanly; releasing prior active hold for the same `(user_id, showtime_id)` inside a single user action prevents deadlocking oneself against `MAX_TICKETS_PER_USER_PER_EVENT`. (Explicitly logged as ADR).
- **Authoritative Clock:** `expires_at` is always compared against PostgreSQL `now()` / backend `Clock.now()`.
- **Background Sweeper:** Because Redis TTL expiry events are best-effort (and Redis could restart or be flushed), a recurring **JobRunr** job polls `seat_holds WHERE status = 'ACTIVE' AND expires_at <= now()`, updates rows atomically back to `AVAILABLE` (and decrements `showtime_ga_inventory.sold_or_held`), clears Redis locks, increments `availability_version`, and inserts outbox events.

## 4. Verified vs Assumed
- **Verified (Public Ticketmaster Help):** Checkout timer (5–10 min typical) holds seats exclusively after selection submission; hitting `00:00` releases seats back into public sale and notifies the fan.
- **Assumed:** Ticketmaster persists hold records cleanly with opaque lock tokens, binds them to authenticated user/session context, and restores active carts across page reloads; JobRunr + PostgreSQL `expires_at` provides durable recovery even if Redis evicts/restarts.
