# Design: Payments & Webhook Verification

## 1. `PaymentGateway` Port & Implementations
- **Port (`com.showpass.domain.port.PaymentGateway`):**
  - `PaymentIntentResult createIntent(UUID orderId, long amountMinor, String currency, String idempotencyKey)`
  - `PaymentConfirmationResult confirmIntent(String providerIntentId, String simulatedOutcome)`
  - `RefundResult refundPayment(String providerIntentId, long amountMinor, String idempotencyKey)`
  - `Optional<WebhookEvent> verifyAndParseWebhook(String payload, String signatureHeader)`
- **Implementations:**
  - `MockPaymentGateway` (`@ConditionalOnProperty(name = "showpass.integrations.payment-provider", havingValue = "MOCK", matchIfMissing = true)`): deterministic in-memory/stateless intents (`pi_mock_*`), supports `SUCCEEDED` or `FAILED` (`card_declined`) outcomes and HMAC-SHA256 webhook signature (`X-Mock-Signature`).
  - `StripePaymentGateway` (`havingValue = "STRIPE"`): uses `stripe-java` SDK (`PaymentIntent.create`, `Refund.create`, `Webhook.constructEvent`).
- **Contract Testing:** Abstract `PaymentGatewayContractTest` verifies intent creation, capture/confirm, refund, and invalid webhook rejection against `MockPaymentGateway`.

## 2. Webhook Endpoint & Deduplication
- `POST /api/v1/webhooks/payments`: public endpoint verified by `PaymentGateway.verifyAndParseWebhook(...)`, deduplicated by `payment_webhook_events(provider_event_id UNIQUE)`.
- On `payment_intent.succeeded`, invokes `ConfirmOrderUseCase`. On `payment_intent.payment_failed`, marks `payments.status = FAILED` and `orders.status = FAILED` (while hold remains active until expiry so fan can retry).
