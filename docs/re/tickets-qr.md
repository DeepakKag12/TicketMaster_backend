# Reverse Engineering: Digital Tickets & Rotating QR (SafeTix-style)

## 1. Publicly Observed Behavior (Verified)
- **Rotating Barcode / QR:** Ticketmaster SafeTix displays a barcode that refreshes every ~15 seconds so static screenshots cannot be shared or reused by scalpers.
- **Ticket Lifecycle States:** Each issued ticket has a clear state (`ACTIVE`, `USED`, `TRANSFERRED`, `RESALE_LISTED`, `CANCELLED`, `REFUNDED`).
- **Downloadable Pass:** Fans can also download a PDF booking summary / pass containing order details and verification reference.

## 2. Inferred Architecture & Assumptions (Assumed)
- **Time-Windowed HMAC (`TOTP`-style) QR Payload:** Each ticket stores a unique `qr_secret` (`32` random bytes, never exposed directly). `GET /api/v1/tickets/{id}/qr` issues `{ ticketId, window, sig }` where `sig = HMAC-SHA256(qr_secret, ticketId + ":" + floor(epochSec / 15))` and `ttlSeconds` until the next 15s boundary. Gate verification accepts `currentWindow` and `currentWindow - 1` (15s clock-skew grace) and rejects older windows (screenshots).
- **OpenPDF Pass Generation:** `TicketRenderer` generates a clean PDF pass using OpenPDF with event, venue, showtime, seat/GA details, and ticket code.
