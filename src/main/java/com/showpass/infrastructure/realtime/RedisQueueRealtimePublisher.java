package com.showpass.infrastructure.realtime;

import com.showpass.domain.port.QueueRealtimePublisher;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/** Broadcasts waiting-room batch updates and individual admissions over STOMP. */
@Component
public class RedisQueueRealtimePublisher implements QueueRealtimePublisher {

  private final SimpMessagingTemplate messagingTemplate;

  public RedisQueueRealtimePublisher(SimpMessagingTemplate messagingTemplate) {
    this.messagingTemplate = messagingTemplate;
  }

  @Override
  public void publishBatchUpdate(
      UUID showtimeId, long totalWaiting, int admittedCount, Instant timestamp) {
    messagingTemplate.convertAndSend(
        "/topic/queue/" + showtimeId,
        Map.of(
            "type",
            "BATCH_ADMITTED",
            "showtimeId",
            showtimeId.toString(),
            "totalWaiting",
            totalWaiting,
            "admittedCount",
            admittedCount,
            "timestamp",
            timestamp.toString()));
  }

  @Override
  public void publishUserAdmitted(
      UUID showtimeId, UUID userId, String admissionToken, Instant expiresAt) {
    messagingTemplate.convertAndSend(
        "/topic/queue/" + showtimeId + "/user/" + userId,
        Map.of(
            "type",
            "USER_ADMITTED",
            "showtimeId",
            showtimeId.toString(),
            "admissionToken",
            admissionToken,
            "admissionExpiresAt",
            expiresAt.toString()));
  }
}
