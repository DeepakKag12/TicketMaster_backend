# Design: Checkout & Order State Machine

## 1. Schema (`V4__orders_tickets_resale.sql`)
- `orders`: `(id, order_number UNIQUE, user_id, showtime_id, hold_id, status [CREATED|PAYMENT_PENDING|CONFIRMED|FAILED|CANCELLED|REFUNDED|PARTIALLY_REFUNDED], currency, base_subtotal_minor, dynamic_adjustment_minor, fees_minor, tax_minor, discount_minor, grand_total_minor, promo_code, contact_email, contact_phone, payment_intent_id, confirmed_at, cancelled_at, created_at, updated_at)`
- `order_items`: `(id, order_id, show_seat_id, section_id, section_name, row_label, seat_number, quantity, unit_price_minor, currency)`

## 2. Idempotent Checkout Flow
- `CreateOrderUseCase`:
  1. Checks `IdempotencyStore` (`userId + ":order:" + holdToken + ":" + idempotencyKey`).
  2. Validates `seat_holds` exists, owned by `userId`, `status == ACTIVE`, `expires_at > now`.
  3. Inserts `orders` (`PAYMENT_PENDING`) + `order_items` from hold items & snapshotted quote.
  4. Calls `PaymentGateway.createPaymentIntent(...)`, persists `payment_intent_id` + `payments` row (`PENDING`).
  5. Returns `OrderDetail` with `clientSecret` / `paymentIntentId`.
- `ConfirmOrderUseCase` (triggered by payment webhook OR synchronous mock-confirm endpoint):
  1. Transitions `orders` (`PAYMENT_PENDING -> CONFIRMED` conditionally), `seat_holds` (`ACTIVE -> CONVERTED`), `show_seats` (`LOCKED -> BOOKED`).
  2. Atomically increments `promo_codes.used_count` + inserts `promo_redemptions` if `promo_code != null`.
  3. Issues `tickets` via `TicketIssuer`.
  4. Appends `ORDER_CONFIRMED` email to `notification_outbox` and `SEAT_BOOKED` delta to `realtime_outbox`.

## 3. SOLID Checklist
- **SRP:** `CreateOrderUseCase`, `ConfirmOrderUseCase`, and `TicketIssuer` have single responsibilities.
- **DIP:** Uses `PaymentGateway`, `OrderStore`, `TicketIssuer`, `NotificationOutboxPort`.
