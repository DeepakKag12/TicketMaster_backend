package com.showpass.application.usecase.seatmap;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.SeatHoldModels.HoldStatus;
import com.showpass.domain.model.SeatHoldModels.StoredHoldRecord;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.SeatHoldStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Explicitly releases an active seat hold back to general sale. */
@Service
public class ReleaseHoldUseCase {

  private final SeatHoldStore seatHoldStore;
  private final HoldReleaseCoordinator releaseCoordinator;
  private final Authorizer authorizer;
  private final Clock clock;

  public ReleaseHoldUseCase(
      SeatHoldStore seatHoldStore,
      HoldReleaseCoordinator releaseCoordinator,
      Authorizer authorizer,
      Clock clock) {
    this.seatHoldStore = seatHoldStore;
    this.releaseCoordinator = releaseCoordinator;
    this.authorizer = authorizer;
    this.clock = clock;
  }

  @Transactional
  public void execute(String holdToken) {
    StoredHoldRecord hold =
        seatHoldStore
            .findByToken(holdToken)
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Seat hold not found."));

    authorizer.requireOwnershipOrAdmin(hold.userId());

    if (hold.status() == HoldStatus.ACTIVE) {
      releaseCoordinator.transitionAndRelease(hold, HoldStatus.RELEASED, clock.now());
    }
  }
}
