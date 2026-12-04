package com.showpass.infrastructure.payment;

import com.showpass.domain.port.PaymentGateway;
import com.showpass.infrastructure.config.ShowPassProperties;
import com.stripe.StripeClient;
import com.stripe.model.Event;
import com.stripe.model.PaymentIntent;
import com.stripe.model.Refund;
import com.stripe.net.RequestOptions;
import com.stripe.net.Webhook;
import com.stripe.param.PaymentIntentCreateParams;
import com.stripe.param.RefundCreateParams;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Stripe SDK payment gateway active when showpass.integrations.payment-provider=STRIPE. */
@Component
@ConditionalOnProperty(name = "showpass.payments.provider", havingValue = "STRIPE")
public class StripePaymentGateway implements PaymentGateway {

  private final StripeClient stripeClient;
  private final String webhookSecret;

  public StripePaymentGateway(ShowPassProperties properties) {
    this.stripeClient = new StripeClient(properties.payments().stripeApiKey());
    this.webhookSecret = properties.payments().stripeWebhookSecret();
  }

  @Override
  public String providerName() {
    return "STRIPE";
  }

  @Override
  public PaymentIntentCreation createIntent(
      UUID orderId, long amountMinor, String currency, String idempotencyKey) {
    try {
      PaymentIntentCreateParams params =
          PaymentIntentCreateParams.builder()
              .setAmount(amountMinor)
              .setCurrency(currency.toLowerCase(Locale.ROOT))
              .putMetadata("orderId", orderId.toString())
              .setAutomaticPaymentMethods(
                  PaymentIntentCreateParams.AutomaticPaymentMethods.builder()
                      .setEnabled(true)
                      .build())
              .build();
      RequestOptions opts = RequestOptions.builder().setIdempotencyKey(idempotencyKey).build();
      PaymentIntent intent = stripeClient.paymentIntents().create(params, opts);
      return new PaymentIntentCreation(intent.getId(), intent.getClientSecret());
    } catch (Exception ex) {
      throw new IllegalStateException("Stripe PaymentIntent creation failed", ex);
    }
  }

  @Override
  public PaymentConfirmation confirmIntent(String providerIntentId, String simulatedOutcome) {
    try {
      PaymentIntent intent = stripeClient.paymentIntents().retrieve(providerIntentId);
      boolean ok = "succeeded".equalsIgnoreCase(intent.getStatus());
      return new PaymentConfirmation(
          ok, providerIntentId, ok ? null : "Status: " + intent.getStatus());
    } catch (Exception ex) {
      return new PaymentConfirmation(false, providerIntentId, ex.getMessage());
    }
  }

  @Override
  public RefundResult refundPayment(
      String providerIntentId, long amountMinor, String idempotencyKey) {
    try {
      RefundCreateParams params =
          RefundCreateParams.builder()
              .setPaymentIntent(providerIntentId)
              .setAmount(amountMinor)
              .build();
      RequestOptions opts = RequestOptions.builder().setIdempotencyKey(idempotencyKey).build();
      Refund refund = stripeClient.refunds().create(params, opts);
      return new RefundResult(
          "succeeded".equalsIgnoreCase(refund.getStatus()), refund.getId(), amountMinor);
    } catch (Exception ex) {
      throw new IllegalStateException("Stripe refund failed", ex);
    }
  }

  @Override
  public Optional<WebhookEvent> verifyAndParseWebhook(String payload, String signatureHeader) {
    try {
      Event event = Webhook.constructEvent(payload, signatureHeader, webhookSecret);
      var objOpt = event.getDataObjectDeserializer().getObject();
      if (objOpt.isEmpty() || !(objOpt.get() instanceof PaymentIntent pi)) {
        return Optional.empty();
      }
      String reason =
          pi.getLastPaymentError() != null ? pi.getLastPaymentError().getMessage() : null;
      return Optional.of(new WebhookEvent(event.getId(), event.getType(), pi.getId(), reason));
    } catch (Exception ex) {
      return Optional.empty();
    }
  }
}
