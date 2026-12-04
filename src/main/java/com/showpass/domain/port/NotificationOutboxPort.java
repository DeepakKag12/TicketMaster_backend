package com.showpass.domain.port;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Transactional outbox port for reliable asynchronous email notifications. */
public interface NotificationOutboxPort {

  record NotificationOutboxItem(
      UUID id,
      UUID userId,
      String recipientEmail,
      String eventType,
      String subject,
      Map<String, Object> payload,
      int attempts,
      int maxAttempts) {}

  UUID enqueue(
      UUID userId,
      String recipientEmail,
      String eventType,
      String subject,
      Map<String, Object> payload);

  List<NotificationOutboxItem> claimDuePending(Instant now, int batchSize);

  void markSent(UUID id, Instant sentAt);

  void recordFailure(
      UUID id, int nextAttempts, boolean deadLetter, Instant nextAttemptAt, String error);
}
