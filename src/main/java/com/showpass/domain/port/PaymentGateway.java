package com.showpass.domain.port;

import java.util.Optional;
import java.util.UUID;

/** Payment gateway abstraction supporting Mock and Stripe implementations. */
public interface PaymentGateway {

  String providerName();

  PaymentIntentCreation createIntent(
      UUID orderId, long amountMinor, String currency, String idempotencyKey);

  PaymentConfirmation confirmIntent(String providerIntentId, String simulatedOutcome);

  RefundResult refundPayment(String providerIntentId, long amountMinor, String idempotencyKey);

  Optional<WebhookEvent> verifyAndParseWebhook(String payload, String signatureHeader);

  record PaymentIntentCreation(String providerIntentId, String clientSecret) {}

  record PaymentConfirmation(boolean succeeded, String providerIntentId, String failureReason) {}

  record RefundResult(boolean succeeded, String refundId, long refundedAmountMinor) {}

  record WebhookEvent(
      String providerEventId, String eventType, String providerIntentId, String failureReason) {}
}
