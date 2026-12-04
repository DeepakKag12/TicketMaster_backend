package com.showpass.application.usecase.seatmap;

import com.showpass.domain.model.SeatHoldModels.HeldItemView;
import com.showpass.domain.model.SeatHoldModels.HoldStatus;
import com.showpass.domain.model.SeatHoldModels.OutboxEventType;
import com.showpass.domain.model.SeatHoldModels.SeatDeltaItem;
import com.showpass.domain.model.SeatHoldModels.SeatStatusView;
import com.showpass.domain.model.SeatHoldModels.StoredHoldRecord;
import com.showpass.domain.port.RealtimeOutboxWriter;
import com.showpass.domain.port.SeatHoldStore;
import com.showpass.domain.port.SeatInventory;
import com.showpass.domain.port.SeatInventory.ReleasedSeatRef;
import com.showpass.domain.port.SeatLockManager;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Shared hold release/expiry helper preserving DB, Redis, and transactional outbox invariants. */
@Component
public class HoldReleaseCoordinator {

  private final SeatHoldStore seatHoldStore;
  private final SeatInventory seatInventory;
  private final SeatLockManager seatLockManager;
  private final RealtimeOutboxWriter outboxWriter;

  public HoldReleaseCoordinator(
      SeatHoldStore seatHoldStore,
      SeatInventory seatInventory,
      SeatLockManager seatLockManager,
      RealtimeOutboxWriter outboxWriter) {
    this.seatHoldStore = seatHoldStore;
    this.seatInventory = seatInventory;
    this.seatLockManager = seatLockManager;
    this.outboxWriter = outboxWriter;
  }

  public boolean transitionAndRelease(StoredHoldRecord hold, HoldStatus targetStatus, Instant now) {
    if (!seatHoldStore.transitionStatus(hold.holdId(), HoldStatus.ACTIVE, targetStatus, now)) {
      return false;
    }

    List<UUID> showSeatIds =
        hold.items().stream().map(HeldItemView::showSeatId).filter(Objects::nonNull).toList();
    List<UUID> seatIds =
        hold.items().stream().map(HeldItemView::seatId).filter(Objects::nonNull).toList();

    List<SeatDeltaItem> reservedDeltas = new ArrayList<>();
    if (!showSeatIds.isEmpty()) {
      List<ReleasedSeatRef> releasedRefs =
          seatInventory.releaseReservedSeats(hold.showtimeId(), showSeatIds, hold.userId());
      for (ReleasedSeatRef ref : releasedRefs) {
        reservedDeltas.add(
            new SeatDeltaItem(
                OutboxEventType.SEAT_RELEASED,
                ref.showSeatId(),
                ref.seatId(),
                ref.sectionId(),
                null,
                SeatStatusView.AVAILABLE));
      }
    }

    List<SeatDeltaItem> gaDeltas = new ArrayList<>();
    for (HeldItemView item : hold.items()) {
      if (item.showSeatId() == null) {
        int remainingAfter =
            seatInventory.releaseGeneralAdmission(
                hold.showtimeId(), item.sectionId(), item.quantity());
        gaDeltas.add(
            new SeatDeltaItem(
                OutboxEventType.GA_UPDATED,
                null,
                null,
                item.sectionId(),
                remainingAfter,
                SeatStatusView.AVAILABLE));
      }
    }

    if (!reservedDeltas.isEmpty()) {
      long v = seatInventory.incrementAvailabilityVersion(hold.showtimeId());
      outboxWriter.append(hold.showtimeId(), v, OutboxEventType.SEAT_RELEASED, reservedDeltas);
    }
    if (!gaDeltas.isEmpty()) {
      long v = seatInventory.incrementAvailabilityVersion(hold.showtimeId());
      outboxWriter.append(hold.showtimeId(), v, OutboxEventType.GA_UPDATED, gaDeltas);
    }

    if (!seatIds.isEmpty()) {
      seatLockManager.releaseBatch(hold.showtimeId(), seatIds, hold.userId(), hold.holdToken());
    }
    return true;
  }
}
