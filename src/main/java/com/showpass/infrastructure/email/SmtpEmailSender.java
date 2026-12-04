package com.showpass.infrastructure.email;

import com.showpass.domain.port.EmailSender;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;

/** Sends HTML emails via JavaMailSender (Mailpit in Docker) with console fallback in unit tests. */
@Component
public class SmtpEmailSender implements EmailSender {

  private static final Logger log = LoggerFactory.getLogger(SmtpEmailSender.class);

  private final ObjectProvider<JavaMailSender> mailSenderProvider;
  private final String fromAddress;

  public SmtpEmailSender(
      ObjectProvider<JavaMailSender> mailSenderProvider,
      @Value("${showpass.mail.from:tickets@showpass.dev}") String fromAddress) {
    this.mailSenderProvider = mailSenderProvider;
    this.fromAddress = fromAddress;
  }

  @Override
  public void sendHtml(String to, String subject, String htmlBody) {
    JavaMailSender sender = mailSenderProvider.getIfAvailable();
    if (sender == null) {
      log.info("Email [CONSOLE] to={} subject={}", to, subject);
      return;
    }
    try {
      MimeMessage msg = sender.createMimeMessage();
      MimeMessageHelper helper = new MimeMessageHelper(msg, "UTF-8");
      helper.setFrom(fromAddress);
      helper.setTo(to);
      helper.setSubject(subject);
      helper.setText(htmlBody, true);
      sender.send(msg);
      log.info("Email sent via SMTP to={} subject={}", to, subject);
    } catch (Exception ex) {
      throw new IllegalStateException("SMTP send failed: " + ex.getMessage(), ex);
    }
  }
}
