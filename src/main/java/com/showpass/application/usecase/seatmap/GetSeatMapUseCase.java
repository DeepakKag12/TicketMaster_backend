package com.showpass.application.usecase.seatmap;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.AuthenticatedPrincipal;
import com.showpass.domain.model.SeatHoldModels.SeatMapView;
import com.showpass.domain.model.SeatHoldModels.TicketingPolicySettings;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.SeatMapReadPort;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Returns the showtime seat map layout, live seat statuses, GA pools, and caller hold state. */
@Service
public class GetSeatMapUseCase {

  private final SeatMapReadPort seatMapReadPort;
  private final Authorizer authorizer;
  private final TicketingPolicySettings settings;

  public GetSeatMapUseCase(
      SeatMapReadPort seatMapReadPort, Authorizer authorizer, TicketingPolicySettings settings) {
    this.seatMapReadPort = seatMapReadPort;
    this.authorizer = authorizer;
    this.settings = settings;
  }

  @Transactional(readOnly = true)
  public SeatMapView execute(UUID showtimeId) {
    UUID currentUserId =
        authorizer.currentPrincipal().map(AuthenticatedPrincipal::userId).orElse(null);
    return seatMapReadPort
        .findSeatMap(showtimeId, currentUserId, settings.maxSeatsPerOrder())
        .orElseThrow(
            () ->
                new DomainException(
                    ErrorCode.RESOURCE_NOT_FOUND, "Showtime not found: " + showtimeId));
  }
}
