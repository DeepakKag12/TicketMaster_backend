package com.showpass.application.usecase.seatmap;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.AuthenticatedPrincipal;
import com.showpass.domain.model.SeatHoldModels.AvailabilitySnapshot;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.SeatMapReadPort;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Returns a compact versioned availability snapshot for STOMP gap resync and polling fallback. */
@Service
public class GetAvailabilitySnapshotUseCase {

  private final SeatMapReadPort seatMapReadPort;
  private final Authorizer authorizer;

  public GetAvailabilitySnapshotUseCase(SeatMapReadPort seatMapReadPort, Authorizer authorizer) {
    this.seatMapReadPort = seatMapReadPort;
    this.authorizer = authorizer;
  }

  @Transactional(readOnly = true)
  public AvailabilitySnapshot execute(UUID showtimeId) {
    UUID currentUserId =
        authorizer.currentPrincipal().map(AuthenticatedPrincipal::userId).orElse(null);
    return seatMapReadPort
        .findAvailabilitySnapshot(showtimeId, currentUserId)
        .orElseThrow(
            () ->
                new DomainException(
                    ErrorCode.RESOURCE_NOT_FOUND, "Showtime not found: " + showtimeId));
  }
}
