package com.showpass.application.usecase.seatmap.strategy;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.exception.SeatTakenException;
import com.showpass.domain.model.SeatHoldModels.HeldItemView;
import com.showpass.domain.model.SeatHoldModels.HoldAcquisitionPlan;
import com.showpass.domain.model.SeatHoldModels.OutboxEventType;
import com.showpass.domain.model.SeatHoldModels.ReservedSeatCandidate;
import com.showpass.domain.model.SeatHoldModels.SeatSelectionCommand;
import com.showpass.domain.model.SeatHoldModels.SeatSelectionMode;
import com.showpass.domain.model.SeatHoldModels.SuggestedAlternative;
import com.showpass.domain.port.SeatInventory;
import com.showpass.domain.port.SeatLockManager;
import com.showpass.domain.port.SeatSelectionStrategy;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Selects optimal adjacent seats preferring front-most rows and center alignment within one
 * section.
 */
@Component
public class BestAvailableStrategy implements SeatSelectionStrategy {

  private record RowKey(UUID sectionId, String rowLabel) {}

  private record ScoredBlock(
      int tierOrder, int gridY, double centerDistance, List<ReservedSeatCandidate> seats) {}

  private final SeatInventory seatInventory;
  private final SeatLockManager seatLockManager;

  public BestAvailableStrategy(SeatInventory seatInventory, SeatLockManager seatLockManager) {
    this.seatInventory = seatInventory;
    this.seatLockManager = seatLockManager;
  }

  @Override
  public SeatSelectionMode mode() {
    return SeatSelectionMode.BEST_AVAILABLE;
  }

  @Override
  public HoldAcquisitionPlan selectAndLock(SeatSelectionCommand command) {
    int qty = command.quantity() == null ? 0 : command.quantity();
    if (qty < 1) {
      throw new DomainException(ErrorCode.VALIDATION_ERROR, "Quantity must be at least 1.");
    }

    List<ReservedSeatCandidate> candidates =
        seatInventory.lockBestAvailableCandidates(
            command.showtimeId(), command.tierType(), command.accessibleOnly(), command.now());

    if (command.sectionId() != null) {
      candidates =
          candidates.stream().filter(c -> command.sectionId().equals(c.sectionId())).toList();
    }

    if (candidates.size() < qty) {
      List<SuggestedAlternative> suggestions =
          seatInventory.findSuggestedAlternatives(
              command.showtimeId(), List.of(), 4, command.now());
      throw new SeatTakenException(
          ErrorCode.NO_CONTIGUOUS_SEATS,
          "Only " + candidates.size() + " matching seat(s) available.",
          List.of(),
          suggestions);
    }

    List<ReservedSeatCandidate> chosen;
    boolean splitWarning = false;

    ScoredBlock bestBlock = findBestContiguousBlock(candidates, qty);
    if (bestBlock != null) {
      chosen = bestBlock.seats();
    } else if (command.allowSplit()) {
      chosen =
          candidates.stream()
              .sorted(
                  Comparator.comparingInt(ReservedSeatCandidate::tierDisplayOrder)
                      .thenComparingInt(ReservedSeatCandidate::gridY)
                      .thenComparingInt(ReservedSeatCandidate::gridX))
              .limit(qty)
              .toList();
      splitWarning = qty > 1;
    } else {
      List<SuggestedAlternative> suggestions =
          seatInventory.findSuggestedAlternatives(
              command.showtimeId(), List.of(), 4, command.now());
      throw new SeatTakenException(
          ErrorCode.NO_CONTIGUOUS_SEATS,
          "No "
              + qty
              + " adjacent seats remain together. Enable split seating to book nearby pairs.",
          List.of(),
          suggestions);
    }

    List<UUID> seatIds = chosen.stream().map(ReservedSeatCandidate::seatId).sorted().toList();
    seatInventory.assignLockedSeats(
        command.showtimeId(), seatIds, command.userId(), command.expiresAt());

    Duration ttl = Duration.between(command.now(), command.expiresAt());
    seatLockManager.tryAcquireBatch(
        command.showtimeId(), seatIds, command.userId(), command.holdToken(), ttl);

    List<HeldItemView> items =
        chosen.stream()
            .map(
                c ->
                    new HeldItemView(
                        c.showSeatId(),
                        c.seatId(),
                        c.sectionId(),
                        c.sectionName(),
                        c.rowLabel(),
                        c.seatNumber(),
                        1,
                        c.priceMinorUnits(),
                        c.currency()))
            .toList();

    return new HoldAcquisitionPlan(items, seatIds, splitWarning, OutboxEventType.SEAT_LOCKED, null);
  }

  private ScoredBlock findBestContiguousBlock(List<ReservedSeatCandidate> candidates, int qty) {
    Map<RowKey, List<ReservedSeatCandidate>> byRow = new LinkedHashMap<>();
    for (ReservedSeatCandidate c : candidates) {
      byRow.computeIfAbsent(new RowKey(c.sectionId(), c.rowLabel()), k -> new ArrayList<>()).add(c);
    }

    ScoredBlock best = null;
    for (List<ReservedSeatCandidate> rowSeats : byRow.values()) {
      if (rowSeats.size() < qty) {
        continue;
      }
      rowSeats.sort(Comparator.comparingInt(ReservedSeatCandidate::gridX));
      int minX = rowSeats.get(0).gridX();
      int maxX = rowSeats.get(rowSeats.size() - 1).gridX();
      double rowMidX = (minX + maxX) / 2.0;

      for (int i = 0; i <= rowSeats.size() - qty; i++) {
        boolean contiguous = true;
        for (int offset = 1; offset < qty; offset++) {
          int prevX = rowSeats.get(i + offset - 1).gridX();
          int nextX = rowSeats.get(i + offset).gridX();
          if (nextX - prevX != 1) {
            contiguous = false;
            break;
          }
        }
        if (!contiguous) {
          continue;
        }
        List<ReservedSeatCandidate> window = rowSeats.subList(i, i + qty);
        double blockCenterX = (window.get(0).gridX() + window.get(qty - 1).gridX()) / 2.0;
        double distance = Math.abs(blockCenterX - rowMidX);
        ReservedSeatCandidate anchor = window.get(0);
        ScoredBlock candidateBlock =
            new ScoredBlock(
                anchor.tierDisplayOrder(), anchor.gridY(), distance, List.copyOf(window));
        if (best == null || isBetter(candidateBlock, best)) {
          best = candidateBlock;
        }
      }
    }
    return best;
  }

  private boolean isBetter(ScoredBlock a, ScoredBlock b) {
    if (a.tierOrder() != b.tierOrder()) {
      return a.tierOrder() < b.tierOrder();
    }
    if (a.gridY() != b.gridY()) {
      return a.gridY() < b.gridY();
    }
    return Double.compare(a.centerDistance(), b.centerDistance()) < 0;
  }
}
