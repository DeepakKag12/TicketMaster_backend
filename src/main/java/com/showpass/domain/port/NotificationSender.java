package com.showpass.domain.port;

/** Outbound notification dispatch port (console, Mailpit, or SMTP). */
public interface NotificationSender {

  void sendPasswordReset(String recipientEmail, String recipientName, String resetLink);
}
