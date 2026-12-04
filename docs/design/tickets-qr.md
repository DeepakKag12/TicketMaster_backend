# Design: Tickets, Rotating QR & PDF Rendering

## 1. Rotating QR (`HmacTotpQrSigner`)
- Each `tickets` row generates a 32-byte random `qr_secret` (hex/base64) and human-readable `ticket_code` (`SP-XXXXXX`).
- `TicketQrSigner.generatePayload(ticketId, qrSecret, now)`:
  - `window = now.getEpochSecond() / 15L`
  - `sig = HMAC-SHA256(qrSecret, ticketId + ":" + window)` (Base64URL truncated to 24 chars)
  - Returns `QrTokenResponse(ticketId, ticketCode, qrPayload = "SP1." + ticketId + "." + window + "." + sig, window, expiresAt, ttlSeconds)`
- `TicketQrSigner.verifyPayload(qrPayload, qrSecret, now)`:
  - Accepts `window == currentWindow || window == currentWindow - 1` (15s clock-skew grace); older windows fail as `EXPIRED_QR`.

## 2. OpenPDF Pass (`OpenPdfTicketRenderer`)
- Dependency: `com.github.librepdf:openpdf:2.0.3`.
- Renders clean A4 pass with ShowPass header, event title, venue/city, showtime date, section/row/seat (or GA quantity), order number, and ticket code.
