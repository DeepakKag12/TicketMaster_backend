package com.showpass.infrastructure.jobs;

import com.showpass.domain.port.Clock;
import com.showpass.domain.port.EmailSender;
import com.showpass.domain.port.NotificationOutboxPort;
import com.showpass.domain.port.NotificationOutboxPort.NotificationOutboxItem;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

/**
 * Claims due notification_outbox rows, renders Thymeleaf HTML, retries with backoff, or
 * dead-letters.
 */
@Component
@ConditionalOnProperty(
    name = "showpass.seed.exit-after-run",
    havingValue = "false",
    matchIfMissing = true)
public class NotificationOutboxDispatcher {

  private static final Logger log = LoggerFactory.getLogger(NotificationOutboxDispatcher.class);

  private final NotificationOutboxPort outboxPort;
  private final EmailSender emailSender;
  private final TemplateEngine templateEngine;
  private final TransactionTemplate transactionTemplate;
  private final Clock clock;

  public NotificationOutboxDispatcher(
      NotificationOutboxPort outboxPort,
      EmailSender emailSender,
      TemplateEngine templateEngine,
      TransactionTemplate transactionTemplate,
      Clock clock) {
    this.outboxPort = outboxPort;
    this.emailSender = emailSender;
    this.templateEngine = templateEngine;
    this.transactionTemplate = transactionTemplate;
    this.clock = clock;
  }

  @Scheduled(fixedDelay = 5000)
  public int dispatchDueNotifications() {
    Instant now = clock.now();
    List<NotificationOutboxItem> batch =
        transactionTemplate.execute(status -> outboxPort.claimDuePending(now, 50));
    if (batch == null || batch.isEmpty()) {
      return 0;
    }
    int sentCount = 0;
    for (NotificationOutboxItem item : batch) {
      try {
        String templateName = resolveTemplate(item.eventType());
        Context ctx = new Context();
        item.payload().forEach(ctx::setVariable);
        String html = templateEngine.process(templateName, ctx);
        emailSender.sendHtml(item.recipientEmail(), item.subject(), html);
        outboxPort.markSent(item.id(), clock.now());
        sentCount++;
      } catch (Exception ex) {
        int nextAttempts = item.attempts() + 1;
        boolean deadLetter = nextAttempts >= item.maxAttempts();
        long backoffSeconds = (long) Math.pow(2, Math.min(nextAttempts, 6)) * 15L;
        Instant nextAttemptAt = clock.now().plusSeconds(backoffSeconds);
        outboxPort.recordFailure(
            item.id(), nextAttempts, deadLetter, nextAttemptAt, ex.getMessage());
        log.warn(
            "Notification {} failed (attempt {}/{}, deadLetter={}): {}",
            item.id(),
            nextAttempts,
            item.maxAttempts(),
            deadLetter,
            ex.getMessage());
      }
    }
    return sentCount;
  }

  private static String resolveTemplate(String eventType) {
    return switch (eventType) {
      case "ORDER_CONFIRMED" -> "email/order-confirmed";
      case "EVENT_CANCELLED" -> "email/event-cancelled";
      case "REFUND_ISSUED" -> "email/refund-issued";
      case "TICKET_TRANSFER" -> "email/ticket-transfer";
      default -> "email/order-confirmed";
    };
  }
}
