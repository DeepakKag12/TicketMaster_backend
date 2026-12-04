# Reverse-Engineering Study: Gate Scanner & Check-In

## Scope & Guardrails
Observed from public SafeTix / NFC / rotating-barcode venue entry descriptions and standard offline-capable gate scanner workflows.

## Verified Public Concepts
1. **Rotating Barcode Verification:** Venue scanners read the rotating QR payload (`ticketId + timeBucket + HMAC`) and verify both cryptographic signature and time window (allowing `±1` 30-second bucket for clock skew) so static screenshots expire.
2. **Instant Visual & Audio States:**
   - **VALID (Green):** Marks the ticket `USED`, records `checked_in_at` and `checked_in_by`, and displays seat/section + attendee name.
   - **ALREADY_USED (Amber/Red):** Shows the exact previous scan timestamp and gate/staff member to prevent passback/duplicate entry.
   - **INVALID / CANCELLED / WRONG_SHOWTIME (Red):** Rejects forged, expired, refunded, transferred, or wrong-event tickets.
3. **Offline Venue Resilience:** Stadiums often have poor cellular coverage; scanners prefetch a signed manifest of valid ticket commitments (`ticketId`, `qrSecretHash`, `seatLabel`, `status`) before doors open, verify locally in IndexedDB, and sync queued check-in logs when back online.

## Assumed / Inferred Architecture
- **Scoped Staff Assignment (`event_staff`):** Organizers assign staff (`SCANNER` / `DOOR_MANAGER`) to specific events. Scanners can only verify tickets and fetch offline manifests for events they are assigned to (or if `ORGANIZER` owner / `ADMIN`).
- **Atomic Check-In:** Online verification uses `UPDATE tickets SET status = 'USED', checked_in_at = NOW(), checked_in_by = ? WHERE id = ? AND status = 'ACTIVE'` so concurrent scans at two turnstiles cannot both succeed.
- **Offline Manifest & Reconciliation:** `GET /api/v1/gate/events/{eventId}/manifest` returns an HMAC-signed manifest payload of active tickets for IndexedDB caching; `POST /api/v1/gate/sync` reconciles offline scans idempotently via `clientScanId`.
