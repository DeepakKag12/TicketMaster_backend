package com.showpass.infrastructure.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.showpass.domain.port.PaymentGateway;
import com.showpass.infrastructure.config.ShowPassProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Deterministic local/test payment gateway supporting success, decline, and HMAC webhooks. */
@Component
@ConditionalOnProperty(
    name = "showpass.payments.provider",
    havingValue = "MOCK",
    matchIfMissing = true)
public class MockPaymentGateway implements PaymentGateway {

  private final ObjectMapper objectMapper;
  private final String webhookSecret;

  public MockPaymentGateway(ObjectMapper objectMapper, ShowPassProperties properties) {
    this.objectMapper = objectMapper;
    String configured = properties.payments().stripeWebhookSecret();
    this.webhookSecret =
        (configured == null || configured.isBlank()) ? "mock-webhook-secret" : configured;
  }

  @Override
  public String providerName() {
    return "MOCK";
  }

  @Override
  public PaymentIntentCreation createIntent(
      UUID orderId, long amountMinor, String currency, String idempotencyKey) {
    String intentId =
        "pi_mock_"
            + UUID.nameUUIDFromBytes(
                    (orderId + ":" + idempotencyKey).getBytes(StandardCharsets.UTF_8))
                .toString()
                .replace("-", "")
                .substring(0, 20);
    String secret =
        intentId + "_secret_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    return new PaymentIntentCreation(intentId, secret);
  }

  @Override
  public PaymentConfirmation confirmIntent(String providerIntentId, String simulatedOutcome) {
    if ("FAILED".equalsIgnoreCase(simulatedOutcome)) {
      return new PaymentConfirmation(
          false, providerIntentId, "Your card was declined. Please try another payment method.");
    }
    return new PaymentConfirmation(true, providerIntentId, null);
  }

  @Override
  public RefundResult refundPayment(
      String providerIntentId, long amountMinor, String idempotencyKey) {
    String refundId = "re_mock_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    return new RefundResult(true, refundId, amountMinor);
  }

  @Override
  public Optional<WebhookEvent> verifyAndParseWebhook(String payload, String signatureHeader) {
    if (payload == null || signatureHeader == null || signatureHeader.isBlank()) {
      return Optional.empty();
    }
    String expected = signPayload(payload);
    if (!MessageDigest.isEqual(
        expected.getBytes(StandardCharsets.UTF_8),
        signatureHeader.trim().getBytes(StandardCharsets.UTF_8))) {
      return Optional.empty();
    }
    try {
      JsonNode root = objectMapper.readTree(payload);
      String eventId = root.path("id").asText("");
      String type = root.path("type").asText("");
      String intentId = root.path("data").path("object").path("id").asText("");
      String reason = root.path("data").path("object").path("failure_reason").asText(null);
      if (eventId.isBlank() || type.isBlank() || intentId.isBlank()) {
        return Optional.empty();
      }
      return Optional.of(new WebhookEvent(eventId, type, intentId, reason));
    } catch (Exception ex) {
      return Optional.empty();
    }
  }

  public String signPayload(String payload) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception ex) {
      throw new IllegalStateException(ex);
    }
  }
}
