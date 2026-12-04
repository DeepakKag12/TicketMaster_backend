package com.showpass.infrastructure.email;

import com.showpass.domain.port.NotificationSender;
import com.showpass.infrastructure.config.ShowPassProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** SMTP / Mailpit email sender active when EMAIL_PROVIDER is 'mailpit' or 'smtp'. */
@Component
@ConditionalOnExpression("'${showpass.email.provider:console}' != 'console'")
public class SmtpNotificationSender implements NotificationSender {

  private final JavaMailSender mailSender;
  private final ShowPassProperties properties;

  public SmtpNotificationSender(JavaMailSender mailSender, ShowPassProperties properties) {
    this.mailSender = mailSender;
    this.properties = properties;
  }

  @Override
  public void sendPasswordReset(String recipientEmail, String recipientName, String resetLink) {
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(properties.email().fromAddress());
    message.setTo(recipientEmail);
    message.setSubject("Reset your ShowPass password");
    message.setText(
        "Hi "
            + recipientName
            + ",\n\nUse this single-use link (valid for 30 minutes) to reset your ShowPass"
            + " password:\n\n"
            + resetLink
            + "\n\nIf you did not request this, you can safely ignore this message.\n");
    mailSender.send(message);
  }
}
