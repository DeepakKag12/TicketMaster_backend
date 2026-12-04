package com.showpass.domain.model;

import java.time.Instant;
import java.util.UUID;

/** Domain models for the virtual waiting room & admission passes. */
public final class WaitingRoomModels {

  private WaitingRoomModels() {}

  public enum QueueStatus {
    NONE,
    QUEUED,
    ADMITTED
  }

  public record QueueConfig(int batchSize, int intervalSeconds) {}

  public record QueuePositionSnapshot(
      UUID showtimeId,
      QueueStatus status,
      long position,
      long totalWaiting,
      long estimatedWaitSeconds,
      String admissionToken,
      Instant admissionExpiresAt,
      int batchSize,
      int intervalSeconds,
      boolean highDemand) {}

  public record QueueAdmissionClaims(
      UUID showtimeId, UUID userId, Instant issuedAt, Instant expiresAt, UUID jti) {}
}
