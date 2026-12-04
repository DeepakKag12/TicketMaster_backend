# RE: Seat Selection & Limits (`re/seat-selection.md`)

## 1. Public Observation (Ticketmaster & BookMyShow Behavior)
- **Quantity Limits:** Events specify an organizer-defined per-order/account ticket limit (commonly `2` to `8`; ShowPass uses `min(MAX_SEATS_PER_ORDER, event.ticketLimitPerOrder)` and cumulative `MAX_TICKETS_PER_USER_PER_EVENT`). Attempting to select beyond the limit surfaces an immediate inline notice (`"You can select up to N tickets for this event"`) and disables extra selections.
- **Manual Map Selection vs. Best Available:**
  - *Manual:* Fans tap exact seats on the SVG map into a local draft tray (no backend hold exists until clicking `"Hold seats and continue"` — public Ticketmaster docs confirm clicking seats on the map does not remove them from inventory until checkout hold begins).
  - *Best Available:* Fans pick desired seat count (and optional price tier/section preference + `"Allow split seats"` toggle), and the system allocates the best contiguous row block preferring center (`grid_x` near row midpoint) and closer-to-stage rows (`grid_y` smallest).
  - *General Admission:* Fans select quantity `1..N` in a GA zone without picking coordinates.

## 2. Inferred Rules & Edge Cases
- **Orphan Single-Seat Check (Optional Soft UX Warning):** Picking seats leaving a lone unbookable gap or clicking a seat taken meanwhile returns clean guidance.
- **Mid-Selection Conflict:** If another fan locks a seat in the user's local draft tray before `"Hold seats and continue"`, a real-time WebSocket event removes/marks that seat `LOCKED` (`"Held by another fan"`) with a gentle toast notification.
- **Cumulative Account Limit:** Before locking, the server adds: `(already BOOKED seats/GA tickets for this user + this event) + (ACTIVE hold items for this user + this event excluding replaced hold) + requestedQuantity <= MAX_TICKETS_PER_USER_PER_EVENT` (and per-hold `<= min(MAX_SEATS_PER_ORDER, event.ticketLimitPerOrder)`).
- **Best-Available Splitting Fallback:** If contiguous seats (`N` in same row within one section with consecutive `grid_x` excluding aisles? Wait: consecutive seat order with `seat_number` / `grid_x` gaps checked) are unavailable, Best Available splits across rows/pairs ONLY if `allowSplit == true` and flags `splitWarning: true` in the response.

## 3. Failure Handling
- `400 / 422`: Invalid quantity (`<= 0`), exceeding per-order or per-event cumulative limit (`TICKET_LIMIT_EXCEEDED`), or mixing invalid IDs.
- `409 SEAT_TAKEN`: Contention lost on one or more seats; response includes exact `unavailableSeatIds[]` and up to 3 nearby available `suggestedAlternatives[]` (same section or comparable price tier).

## 4. Verified vs Assumed
- **Verified (Public Ticketmaster Help):** Selecting seats in the map tray does not reserve them until hold/checkout starts; strict ticket-limit error prevents proceeding past the event limit; Best Available prefers front-center contiguous seats.
- **Assumed:** Ticketmaster's Best Available engine assigns a precomputed desirability rank per seat/row/section and scans contiguous runs atomically using DB row locking (`FOR UPDATE SKIP LOCKED` or partitioned queue); ShowPass implements `SeatSelectionStrategy` (`ManualSelectionStrategy`, `BestAvailableStrategy`, `GeneralAdmissionStrategy`) with center-front scoring and `FOR UPDATE SKIP LOCKED`.
