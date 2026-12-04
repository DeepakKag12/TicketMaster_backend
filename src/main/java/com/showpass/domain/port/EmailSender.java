package com.showpass.domain.port;

/** Email delivery port (SMTP / Console). */
public interface EmailSender {

  void sendHtml(String to, String subject, String htmlBody);
}
