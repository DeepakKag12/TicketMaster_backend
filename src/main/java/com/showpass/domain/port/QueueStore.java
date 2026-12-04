package com.showpass.domain.port;

import com.showpass.domain.model.WaitingRoomModels.QueueConfig;
import com.showpass.domain.model.WaitingRoomModels.QueuePositionSnapshot;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Redis-backed virtual waiting room sorted-set store. */
public interface QueueStore {

  QueuePositionSnapshot join(UUID showtimeId, UUID userId, boolean highDemand, Instant now);

  QueuePositionSnapshot getStatus(UUID showtimeId, UUID userId, boolean highDemand);

  List<UUID> popNextBatch(UUID showtimeId, int batchSize, Duration admissionTtl, Instant now);

  boolean isAdmitted(UUID showtimeId, UUID userId);

  Optional<Instant> admissionExpiry(UUID showtimeId, UUID userId);

  void storeAdmissionToken(
      UUID showtimeId,
      UUID userId,
      String admissionToken,
      Duration admissionTtl,
      Instant expiresAt);

  Optional<String> getStoredAdmissionToken(UUID showtimeId, UUID userId);

  void leave(UUID showtimeId, UUID userId);

  void configureRoom(UUID showtimeId, QueueConfig config);

  QueueConfig getConfig(UUID showtimeId);

  List<UUID> activeShowtimeIds();

  long waitingCount(UUID showtimeId);
}
