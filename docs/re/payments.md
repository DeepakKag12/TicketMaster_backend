# Reverse Engineering: Payments & Webhooks

## 1. Publicly Observed Behavior (Verified)
- **Payment Intent & Method Capture:** Modern ticketing checkouts initiate a payment intent/session, collect card/UPI/wallet details in a hosted or tokenized widget, and confirm asynchronously via gateway webhook or redirect.
- **Retry While Seats Are Held:** If a card declines or fails, the fan sees a clear actionable failure message and can retry with another payment method while the seat hold timer is still active.
- **Webhook-Driven Confirmation:** Gateway webhooks (`payment_intent.succeeded`, `payment_intent.payment_failed`) are the source of truth for final confirmation and refund settlement.

## 2. Inferred Architecture & Assumptions (Assumed)
- **Hexagonal `PaymentGateway` Port:** Abstracting `createPaymentIntent`, `confirmOrCapture`, `refund`, and `verifyWebhookSignature` lets the app run identically with `MockPaymentGateway` (local/test deterministic success/decline/delay modes) or `StripePaymentGateway` (live test-mode keys).
- **Idempotent `payments` Table + `webhook_events` Dedup:** Storing `provider_intent_id` and `provider_event_id` (`UNIQUE`) guarantees duplicate Stripe webhook deliveries are safely ignored (`200 OK` no-op).
- **Webhook Signature Verification:** Verifying `Stripe-Signature` (or `X-Mock-Signature` HMAC in mock mode) prevents spoofed payment confirmations.
