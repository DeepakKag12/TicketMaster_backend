# Design: Gate Scanner & Check-In

## Goals
Provide venue gate staff (`SCANNER` assigned in `event_staff`, event `ORGANIZER`, or `ADMIN`) with low-latency rotating QR verification, duplicate-scan detection, and offline manifest caching + reconciliation.

## Schema (`V5__organizer_presale.sql`)
- `event_staff (id PK, event_id FK, user_id FK, staff_role CHECK ('SCANNER','DOOR_MANAGER'), assigned_by FK, created_at, UNIQUE(event_id, user_id))`
- `check_in_logs (id PK, event_id FK, showtime_id FK, ticket_id FK NULL, scanned_by FK, result_status CHECK ('VALID','ALREADY_USED','INVALID','EXPIRED','CANCELLED','WRONG_SHOWTIME'), client_scan_id VARCHAR(128), qr_code_snippet VARCHAR(64), scanned_at TIMESTAMPTZ)` with `UNIQUE(client_scan_id)` where not null for idempotent offline sync.

## Verification Flow (`POST /api/v1/gate/verify`)
1. Caller must be `ADMIN`, the event's `ORGANIZER`, or listed in `event_staff` for `showtime.eventId`.
2. Parse QR payload `SP:{ticketCode}:{bucket}:{hmac}` (or raw `ticketCode` fallback only if `allowManualLookup` is false? For manual entry in UI, we also allow entering the full rotating payload OR `ticketCode` + explicit manual override flag audited in `check_in_logs`).
3. Verify HMAC signature via `TicketQrSigner.verify(payload, now)` (`±1` 30s bucket tolerance). If signature/bucket fails -> record `EXPIRED` or `INVALID` in `check_in_logs` and return structured `GateVerifyResponse`.
4. Look up ticket + showtime + seat info:
   - If ticket belongs to a different showtime -> `WRONG_SHOWTIME`.
   - If `status == 'CANCELLED'` or `'REFUNDED'` or `'TRANSFERRED'` -> `CANCELLED` / `INVALID`.
   - If `status == 'USED'` -> `ALREADY_USED` (returning `checkedInAt` and previous scanner).
   - Otherwise execute atomic `UPDATE tickets SET status = 'USED', checked_in_at = NOW(), checked_in_by = ? WHERE id = ? AND status = 'ACTIVE'`:
     - If `1` row updated -> `VALID`, log to `check_in_logs` + `audit_logs`, return attendee/seat details.
     - If `0` rows updated (race condition between 2 gates) -> re-read ticket and return `ALREADY_USED`.

## Offline PWA Flow
- `GET /api/v1/gate/events/{eventId}/manifest`: Returns active tickets (`ticketId`, `ticketCode`, `qrSecretHash`, `showtimeId`, `seatLabel`, `attendeeName`) plus a manifest HMAC signature for IndexedDB storage.
- `POST /api/v1/gate/sync`: Accepts batched offline scans with `clientScanId`, reconciles idempotently against `tickets` and `check_in_logs`, and returns per-scan outcomes.
