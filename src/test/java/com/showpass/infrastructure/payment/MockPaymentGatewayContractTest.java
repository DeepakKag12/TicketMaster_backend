package com.showpass.infrastructure.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.showpass.domain.port.PaymentGateway;
import com.showpass.infrastructure.config.ShowPassProperties;
import org.junit.jupiter.api.Test;

class MockPaymentGatewayContractTest extends PaymentGatewayContractTest {

  private final MockPaymentGateway mockGateway =
      new MockPaymentGateway(
          new ObjectMapper(),
          new ShowPassProperties(
              new ShowPassProperties.AppProperties(
                  "http://localhost:5173", "http://localhost:8080", "INR"),
              null,
              null,
              new ShowPassProperties.PaymentProperties("MOCK", "", "whsec_test"),
              null,
              null));

  @Override
  protected PaymentGateway gateway() {
    return mockGateway;
  }

  @Test
  void validHmacWebhookSignatureParsesEvent() {
    String payload =
        "{\"id\":\"evt_mock_1\",\"type\":\"payment_intent.succeeded\",\"data\":{\"object\":{\"id\":\"pi_mock_123\"}}}";
    String sig = mockGateway.signPayload(payload);
    var parsed = mockGateway.verifyAndParseWebhook(payload, sig);
    assertThat(parsed).isPresent();
    assertThat(parsed.get().providerIntentId()).isEqualTo("pi_mock_123");
  }
}
