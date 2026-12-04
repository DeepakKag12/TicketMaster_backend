package com.showpass.domain.port;

import com.showpass.domain.model.SeatHoldModels.HeldItemView;
import com.showpass.domain.model.SeatHoldModels.ReservedSeatCandidate;
import com.showpass.domain.model.SeatHoldModels.ShowtimeSalePolicy;
import com.showpass.domain.model.SeatHoldModels.SuggestedAlternative;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Authoritative PostgreSQL inventory lock, unlock, and availability query port. */
public interface SeatInventory {

  Optional<ShowtimeSalePolicy> findShowtimePolicy(UUID showtimeId);

  ShowtimeCapacitySummary findShowtimeCapacity(UUID showtimeId);

  record ShowtimeCapacitySummary(int totalCapacity, int remainingCapacity) {}

  /**
   * Locks exact requested seats via single conditional UPDATE; returns locked items or conflicts.
   */
  List<HeldItemView> lockManualSeats(
      UUID showtimeId, List<UUID> seatIds, UUID userId, Instant now, Instant lockedUntil);

  List<UUID> findUnavailableSeatIds(UUID showtimeId, List<UUID> requestedSeatIds, Instant now);

  List<SuggestedAlternative> findSuggestedAlternatives(
      UUID showtimeId, List<UUID> excludeSeatIds, int limit, Instant now);

  /** Fetches candidate available/expired seats locked with FOR UPDATE SKIP LOCKED. */
  List<ReservedSeatCandidate> lockBestAvailableCandidates(
      UUID showtimeId, String tierType, boolean accessibleOnly, Instant now);

  /** Finalizes locked status on chosen Best-Available seat IDs. */
  void assignLockedSeats(UUID showtimeId, List<UUID> seatIds, UUID userId, Instant lockedUntil);

  /** Atomically increments GA section sold_or_held counter and returns updated item + remaining. */
  GaReservationResult reserveGeneralAdmission(UUID showtimeId, UUID sectionId, int quantity);

  record GaReservationResult(HeldItemView item, int remainingAfter) {}

  /**
   * Releases reserved seats owned by user back to AVAILABLE; returns affected showSeatIds &
   * seatIds.
   */
  List<ReleasedSeatRef> releaseReservedSeats(UUID showtimeId, List<UUID> showSeatIds, UUID userId);

  record ReleasedSeatRef(UUID showSeatId, UUID seatId, UUID sectionId) {}

  /** Releases GA tickets back to available pool and returns remaining count after release. */
  int releaseGeneralAdmission(UUID showtimeId, UUID sectionId, int quantity);

  /** Atomically increments showtimes.availability_version and returns the new monotonic version. */
  long incrementAvailabilityVersion(UUID showtimeId);

  /** Counts total active held + booked tickets owned by a user for an event. */
  int countUserTicketsForEvent(UUID userId, UUID eventId, Instant now);

  void markSeatsBooked(UUID showtimeId, List<UUID> showSeatIds);

  void releaseBookedSeats(UUID showtimeId, List<UUID> showSeatIds);

  void updateEventAndShowtimesStatus(UUID eventId, String eventStatus, String showtimeStatus);
}
