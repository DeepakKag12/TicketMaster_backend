package com.showpass.infrastructure.email;

import com.showpass.domain.port.NotificationSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Console notification adapter active when EMAIL_PROVIDER=console (default local setup). */
@Component
@ConditionalOnProperty(
    name = "showpass.email.provider",
    havingValue = "console",
    matchIfMissing = true)
public class ConsoleNotificationSender implements NotificationSender {

  private static final Logger log = LoggerFactory.getLogger(ConsoleNotificationSender.class);

  @Override
  public void sendPasswordReset(String recipientEmail, String recipientName, String resetLink) {
    log.info(
        "[EMAIL-CONSOLE] Password reset requested | to={} | recipientName={} | resetLink={}",
        recipientEmail,
        recipientName,
        resetLink);
  }
}
