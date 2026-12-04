# Design: Capped Fan-to-Fan Resale Marketplace

## 1. Schema & Endpoints
- `resale_listings`: `(id, ticket_id, seller_user_id, showtime_id, event_id, original_face_value_minor, asking_price_minor, platform_fee_minor, buyer_total_minor, currency, status [ACTIVE|SOLD|CANCELLED], buyer_user_id, sold_at, created_at)`.
- **Price Cap:** `askingPriceMinor >= 10000` (₹100) and `askingPriceMinor <= Math.round(originalFaceValueMinor * 1.10)` (110% cap). Platform resale fee = `5%` of `askingPriceMinor`.
- **Endpoints:**
  - `GET /api/v1/resale/listings`: public browsable active resale listings (filterable by `eventId`).
  - `POST /api/v1/resale/listings`: seller lists an `ACTIVE` ticket -> sets `tickets.status = RESALE_LISTED`.
  - `DELETE /api/v1/resale/listings/{listingId}`: seller cancels active listing -> restores `tickets.status = ACTIVE`.
  - `POST /api/v1/resale/listings/{listingId}/purchase` (`Idempotency-Key`): atomic conditional `UPDATE resale_listings SET status = 'SOLD', buyer_user_id = :buyerId, sold_at = :now WHERE id = :id AND status = 'ACTIVE'`, charges buyer via `PaymentGateway`, rotates `tickets.qr_secret`, transfers `tickets.owner_user_id = buyerId` & `status = ACTIVE`, enqueues buyer/seller notifications.
