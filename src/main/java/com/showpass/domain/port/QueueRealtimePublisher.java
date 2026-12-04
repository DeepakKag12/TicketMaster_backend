package com.showpass.domain.port;

import java.time.Instant;
import java.util.UUID;

/** Publishes waiting-room batch progress and user admission events over STOMP. */
public interface QueueRealtimePublisher {

  void publishBatchUpdate(UUID showtimeId, long totalWaiting, int admittedCount, Instant timestamp);

  void publishUserAdmitted(UUID showtimeId, UUID userId, String admissionToken, Instant expiresAt);
}
