package com.showpass.domain.port;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/** Layer-1 fast distributed gate for atomic all-or-nothing batch seat holds. */
public interface SeatLockManager {

  enum SeatLockOutcome {
    ACQUIRED,
    CONTENTION,
    BYPASSED
  }

  record SeatLockResult(SeatLockOutcome outcome, List<UUID> conflictingSeatIds) {
    public boolean isContention() {
      return outcome == SeatLockOutcome.CONTENTION;
    }

    public boolean isAcquired() {
      return outcome == SeatLockOutcome.ACQUIRED;
    }
  }

  SeatLockResult tryAcquireBatch(
      UUID showtimeId, List<UUID> seatIds, UUID userId, String holdToken, Duration ttl);

  void releaseBatch(UUID showtimeId, List<UUID> seatIds, UUID userId, String holdToken);
}
