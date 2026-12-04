# Reverse Engineering: Checkout & Order State Machine

## 1. Publicly Observed Behavior (Verified)
- **Order Summary & Total-Before-Pay:** Checkout presents held seats/GA zones, itemized subtotal, fees, taxes, promo discount, and all-in total before collecting payment.
- **Visible Hold Timer:** The remaining seat-hold countdown stays pinned throughout checkout; if it hits zero before confirmation, the fan cannot pay for expired seats.
- **Contact & Terms Gate:** Fans confirm attendee email/phone and accept terms of sale before submitting payment.
- **Double-Submit Protection:** Clicking "Pay" multiple times or retrying after a network glitch must never create duplicate orders or double-charge.
- **Clear Order States:** Orders progress from pending payment -> confirmed (or failed/cancelled/refunded).

## 2. Inferred Architecture & Assumptions (Assumed)
- **`orders` + `order_items` + `idempotency_records`:** Requiring an `Idempotency-Key` header on `POST /api/v1/orders` ensures retries return the same `order_id` and `paymentIntentId` without creating a second order.
- **Strict State Machine:** `CREATED` -> `PAYMENT_PENDING` -> `CONFIRMED` | `FAILED` | `CANCELLED` -> `REFUNDED` | `PARTIALLY_REFUNDED`. Transitions validate the expected source state atomically (`UPDATE orders SET status = :next WHERE id = :id AND status = :expected`).
- **Hold-to-Order Atomicity:** Confirming an order transitions `seat_holds.status` from `ACTIVE` -> `CONVERTED` and `show_seats.status` from `LOCKED` -> `BOOKED` inside the same database transaction as ticket issuance.
