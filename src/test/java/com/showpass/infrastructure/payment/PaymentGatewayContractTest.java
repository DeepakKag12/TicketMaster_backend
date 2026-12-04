package com.showpass.infrastructure.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.showpass.domain.port.PaymentGateway;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Contract suite any PaymentGateway implementation (Mock or Stripe) must satisfy. */
public abstract class PaymentGatewayContractTest {

  protected abstract PaymentGateway gateway();

  @Test
  void createConfirmAndRefundIntentContract() {
    PaymentGateway gw = gateway();
    UUID orderId = UUID.randomUUID();
    var intent = gw.createIntent(orderId, 150_000L, "INR", "idem-" + orderId);
    assertThat(intent.providerIntentId()).isNotBlank();
    assertThat(intent.clientSecret()).isNotBlank();

    var declined = gw.confirmIntent(intent.providerIntentId(), "FAILED");
    assertThat(declined.succeeded()).isFalse();

    var ok = gw.confirmIntent(intent.providerIntentId(), "SUCCEEDED");
    assertThat(ok.succeeded()).isTrue();

    var refund = gw.refundPayment(intent.providerIntentId(), 150_000L, "ref-" + orderId);
    assertThat(refund.succeeded()).isTrue();
    assertThat(refund.refundedAmountMinor()).isEqualTo(150_000L);
  }

  @Test
  void invalidWebhookSignatureIsRejected() {
    var parsed =
        gateway()
            .verifyAndParseWebhook(
                "{\"id\":\"evt_1\",\"type\":\"payment_intent.succeeded\"}", "bad");
    assertThat(parsed).isEmpty();
  }
}
