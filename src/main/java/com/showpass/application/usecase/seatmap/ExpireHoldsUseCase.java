package com.showpass.application.usecase.seatmap;

import com.showpass.domain.model.SeatHoldModels.ExpiredHoldCandidate;
import com.showpass.domain.model.SeatHoldModels.HoldStatus;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.SeatHoldStore;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Authoritative PostgreSQL sweeper freeing expired ACTIVE holds across multi-instance deployments.
 */
@Service
public class ExpireHoldsUseCase {

  private final SeatHoldStore seatHoldStore;
  private final HoldReleaseCoordinator releaseCoordinator;
  private final Clock clock;

  public ExpireHoldsUseCase(
      SeatHoldStore seatHoldStore, HoldReleaseCoordinator releaseCoordinator, Clock clock) {
    this.seatHoldStore = seatHoldStore;
    this.releaseCoordinator = releaseCoordinator;
    this.clock = clock;
  }

  @Transactional
  public int execute() {
    Instant now = clock.now();
    List<ExpiredHoldCandidate> expired = seatHoldStore.lockExpiredActiveHolds(now, 200);
    int count = 0;
    for (ExpiredHoldCandidate candidate : expired) {
      var holdOpt = seatHoldStore.findByToken(candidate.holdToken());
      if (holdOpt.isPresent()
          && releaseCoordinator.transitionAndRelease(holdOpt.get(), HoldStatus.EXPIRED, now)) {
        count++;
      }
    }
    return count;
  }
}
