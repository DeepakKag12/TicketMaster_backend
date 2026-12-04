package com.showpass.application.service.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.showpass.domain.model.OrderModels.OrderDetail;
import com.showpass.domain.model.OrderModels.OrderStatus;
import com.showpass.domain.model.OrderModels.PaymentStatus;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.EmailSender;
import com.showpass.domain.port.NotificationOutboxPort;
import com.showpass.domain.port.NotificationOutboxPort.NotificationOutboxItem;
import com.showpass.infrastructure.jobs.NotificationOutboxDispatcher;
import com.showpass.infrastructure.security.HmacTotpQrSigner;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import org.thymeleaf.TemplateEngine;

class Phase4UnitTest {

  @Test
  void rotatingQrAcceptsCurrentAndPreviousWindowButRejectsOlderScreenshots() {
    HmacTotpQrSigner signer = new HmacTotpQrSigner();
    UUID ticketId = UUID.randomUUID();
    String secret = signer.generateSecret();
    Instant t0 = Instant.ofEpochSecond(1_700_000_010L);

    var qr = signer.generatePayload(ticketId, "SP-1234", secret, t0);
    assertThat(signer.verifyPayload(qr.qrPayload(), ticketId, secret, t0)).isTrue();
    assertThat(signer.verifyPayload(qr.qrPayload(), ticketId, secret, t0.plusSeconds(15))).isTrue();
    assertThat(signer.verifyPayload(qr.qrPayload(), ticketId, secret, t0.plusSeconds(35)))
        .isFalse();
    assertThat(signer.verifyPayload(qr.qrPayload(), UUID.randomUUID(), secret, t0)).isFalse();
  }

  @Test
  void refundPolicyEvaluatesCancelledPostponedAndCutoffRules() {
    StandardRefundPolicy policy = new StandardRefundPolicy();
    Instant now = Instant.now();

    OrderDetail farFuture = sampleOrder(now.plusSeconds(72 * 3600L));
    assertThat(policy.evaluate(farFuture, "ON_SALE", now).eligible()).isTrue();
    assertThat(policy.evaluate(farFuture, "ON_SALE", now).fullRefund()).isFalse();

    OrderDetail soon = sampleOrder(now.plusSeconds(12 * 3600L));
    assertThat(policy.evaluate(soon, "ON_SALE", now).eligible()).isFalse();
    assertThat(policy.evaluate(soon, "CANCELLED", now).eligible()).isTrue();
    assertThat(policy.evaluate(soon, "CANCELLED", now).fullRefund()).isTrue();
    assertThat(policy.evaluate(soon, "POSTPONED", now).eligible()).isTrue();
  }

  @Test
  void notificationDispatcherTransitionsToDeadLetterAfterMaxAttempts() {
    NotificationOutboxPort outbox = mock(NotificationOutboxPort.class);
    EmailSender emailSender = mock(EmailSender.class);
    TemplateEngine templateEngine = mock(TemplateEngine.class);
    TransactionTemplate tx =
        new TransactionTemplate() {
          @Override
          public <T> T execute(TransactionCallback<T> action) {
            return action.doInTransaction(mock(TransactionStatus.class));
          }
        };
    Clock clock = Instant::now;

    UUID notifId = UUID.randomUUID();
    when(outbox.claimDuePending(any(), anyInt()))
        .thenReturn(
            List.of(
                new NotificationOutboxItem(
                    notifId,
                    UUID.randomUUID(),
                    "fan@showpass.dev",
                    "ORDER_CONFIRMED",
                    "Subject",
                    Map.of("orderNumber", "SP1"),
                    4,
                    5)));
    when(templateEngine.process(anyString(), any())).thenReturn("<html>ok</html>");
    doThrow(new IllegalStateException("SMTP down")).when(emailSender).sendHtml(any(), any(), any());

    NotificationOutboxDispatcher dispatcher =
        new NotificationOutboxDispatcher(outbox, emailSender, templateEngine, tx, clock);
    int sent = dispatcher.dispatchDueNotifications();

    assertThat(sent).isZero();
    verify(outbox).recordFailure(eq(notifId), eq(5), eq(true), any(), eq("SMTP down"));
  }

  private static OrderDetail sampleOrder(Instant showtimeStart) {
    return new OrderDetail(
        UUID.randomUUID(),
        "SP123456",
        UUID.randomUUID(),
        OrderStatus.CONFIRMED,
        UUID.randomUUID(),
        UUID.randomUUID(),
        "Concert",
        "Stadium",
        showtimeStart,
        "INR",
        100_000L,
        0L,
        16_500L,
        2_970L,
        0L,
        null,
        119_470L,
        "fan@showpass.dev",
        "9876543210",
        "pi_1",
        "sec_1",
        PaymentStatus.SUCCEEDED,
        0L,
        Instant.now(),
        List.of(),
        List.of());
  }
}
