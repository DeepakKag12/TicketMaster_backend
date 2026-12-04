package com.showpass.application.usecase.seatmap;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.SeatHoldModels.HoldStatus;
import com.showpass.domain.model.SeatHoldModels.HoldView;
import com.showpass.domain.model.SeatHoldModels.StoredHoldRecord;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.SeatHoldStore;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Fetches an active hold owned by the caller so browser reloads preserve countdown state. */
@Service
public class GetHoldUseCase {

  private final SeatHoldStore seatHoldStore;
  private final HoldReleaseCoordinator releaseCoordinator;
  private final Authorizer authorizer;
  private final Clock clock;

  public GetHoldUseCase(
      SeatHoldStore seatHoldStore,
      HoldReleaseCoordinator releaseCoordinator,
      Authorizer authorizer,
      Clock clock) {
    this.seatHoldStore = seatHoldStore;
    this.releaseCoordinator = releaseCoordinator;
    this.authorizer = authorizer;
    this.clock = clock;
  }

  @Transactional(noRollbackFor = DomainException.class)
  public HoldView execute(String holdToken) {
    StoredHoldRecord hold =
        seatHoldStore
            .findByToken(holdToken)
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Seat hold not found."));

    authorizer.requireOwnershipOrAdmin(hold.userId());

    Instant now = clock.now();
    if (hold.status() == HoldStatus.ACTIVE && !hold.expiresAt().isAfter(now)) {
      releaseCoordinator.transitionAndRelease(hold, HoldStatus.EXPIRED, now);
      throw new DomainException(ErrorCode.HOLD_EXPIRED, "Your seat hold has expired.");
    }

    if (hold.status() == HoldStatus.EXPIRED) {
      throw new DomainException(ErrorCode.HOLD_EXPIRED, "Your seat hold has expired.");
    }
    if (hold.status() != HoldStatus.ACTIVE) {
      throw new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Seat hold is no longer active.");
    }

    long subtotal =
        hold.items().stream().mapToLong(i -> i.unitPriceMinorUnits() * i.quantity()).sum();
    String currency = hold.items().isEmpty() ? "INR" : hold.items().get(0).currency();

    return new HoldView(
        hold.holdToken(),
        hold.showtimeId(),
        hold.eventId(),
        hold.status(),
        hold.expiresAt(),
        Math.max(0L, hold.expiresAt().getEpochSecond() - now.getEpochSecond()),
        hold.splitWarning(),
        subtotal,
        currency,
        hold.items());
  }
}
