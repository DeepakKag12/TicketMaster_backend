package com.showpass.application.usecase.seatmap.strategy;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.exception.SeatTakenException;
import com.showpass.domain.model.SeatHoldModels.HeldItemView;
import com.showpass.domain.model.SeatHoldModels.HoldAcquisitionPlan;
import com.showpass.domain.model.SeatHoldModels.OutboxEventType;
import com.showpass.domain.model.SeatHoldModels.SeatSelectionCommand;
import com.showpass.domain.model.SeatHoldModels.SeatSelectionMode;
import com.showpass.domain.model.SeatHoldModels.SuggestedAlternative;
import com.showpass.domain.port.SeatInventory;
import com.showpass.domain.port.SeatLockManager;
import com.showpass.domain.port.SeatLockManager.SeatLockResult;
import com.showpass.domain.port.SeatSelectionStrategy;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Locks explicitly chosen reserved seat IDs using Redis fast-gate + PostgreSQL CAS update. */
@Component
public class ManualSelectionStrategy implements SeatSelectionStrategy {

  private final SeatLockManager seatLockManager;
  private final SeatInventory seatInventory;

  public ManualSelectionStrategy(SeatLockManager seatLockManager, SeatInventory seatInventory) {
    this.seatLockManager = seatLockManager;
    this.seatInventory = seatInventory;
  }

  @Override
  public SeatSelectionMode mode() {
    return SeatSelectionMode.MANUAL;
  }

  @Override
  public HoldAcquisitionPlan selectAndLock(SeatSelectionCommand command) {
    List<UUID> requested =
        command.seatIds() == null
            ? List.of()
            : command.seatIds().stream().distinct().sorted().toList();
    if (requested.isEmpty()) {
      throw new DomainException(
          ErrorCode.VALIDATION_ERROR, "At least one seatId is required for MANUAL selection.");
    }

    Duration ttl = Duration.between(command.now(), command.expiresAt());
    SeatLockResult gate =
        seatLockManager.tryAcquireBatch(
            command.showtimeId(), requested, command.userId(), command.holdToken(), ttl);
    if (gate.isContention()) {
      List<SuggestedAlternative> suggestions =
          seatInventory.findSuggestedAlternatives(
              command.showtimeId(), requested, 4, command.now());
      throw new SeatTakenException(
          ErrorCode.SEAT_TAKEN,
          "Selected seat(s) were just locked by another fan.",
          gate.conflictingSeatIds(),
          suggestions);
    }

    List<HeldItemView> locked =
        seatInventory.lockManualSeats(
            command.showtimeId(), requested, command.userId(), command.now(), command.expiresAt());
    if (locked.size() != requested.size()) {
      if (gate.isAcquired()) {
        seatLockManager.releaseBatch(
            command.showtimeId(), requested, command.userId(), command.holdToken());
      }
      List<UUID> unavailable =
          seatInventory.findUnavailableSeatIds(command.showtimeId(), requested, command.now());
      List<SuggestedAlternative> suggestions =
          seatInventory.findSuggestedAlternatives(
              command.showtimeId(), requested, 4, command.now());
      throw new SeatTakenException(
          ErrorCode.SEAT_TAKEN,
          "One or more selected seats are no longer available.",
          unavailable.isEmpty() ? requested : unavailable,
          suggestions);
    }

    return new HoldAcquisitionPlan(locked, requested, false, OutboxEventType.SEAT_LOCKED, null);
  }
}
