package com.showpass.application.usecase.seatmap;

import com.showpass.application.usecase.demand.QuotePriceUseCase;
import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.AuthenticatedPrincipal;
import com.showpass.domain.model.PricingModels.PriceQuote;
import com.showpass.domain.model.SeatHoldModels.HoldView;
import com.showpass.domain.model.SeatHoldModels.SeatMapView;
import com.showpass.domain.model.SeatHoldModels.TicketingPolicySettings;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.SeatHoldStore;
import com.showpass.domain.port.SeatInventory;
import com.showpass.domain.port.SeatMapReadPort;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Returns the showtime seat map layout, live seat statuses, GA pools, and caller hold state. */
@Service
public class GetSeatMapUseCase {

  private final SeatMapReadPort seatMapReadPort;
  private final SeatHoldStore seatHoldStore;
  private final SeatInventory seatInventory;
  private final QuotePriceUseCase quotePriceUseCase;
  private final Authorizer authorizer;
  private final TicketingPolicySettings settings;

  public GetSeatMapUseCase(
      SeatMapReadPort seatMapReadPort,
      SeatHoldStore seatHoldStore,
      SeatInventory seatInventory,
      QuotePriceUseCase quotePriceUseCase,
      Authorizer authorizer,
      TicketingPolicySettings settings) {
    this.seatMapReadPort = seatMapReadPort;
    this.seatHoldStore = seatHoldStore;
    this.seatInventory = seatInventory;
    this.quotePriceUseCase = quotePriceUseCase;
    this.authorizer = authorizer;
    this.settings = settings;
  }

  @Transactional(readOnly = true)
  public SeatMapView execute(UUID showtimeId) {
    UUID currentUserId =
        authorizer.currentPrincipal().map(AuthenticatedPrincipal::userId).orElse(null);
    SeatMapView view =
        seatMapReadPort
            .findSeatMap(showtimeId, currentUserId, settings.maxSeatsPerOrder())
            .orElseThrow(
                () ->
                    new DomainException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Showtime not found: " + showtimeId));
    if (view.activeHold() == null) {
      return view;
    }
    HoldView hold = view.activeHold();
    String promoCode =
        seatHoldStore.findByToken(hold.holdToken()).map(h -> h.promoCode()).orElse(null);
    var policy = seatInventory.findShowtimePolicy(showtimeId).orElse(null);
    if (policy == null) {
      return view;
    }
    int ticketCount = hold.items().stream().mapToInt(i -> i.quantity()).sum();
    PriceQuote quote =
        quotePriceUseCase.buildQuote(
            policy, currentUserId, hold.subtotalMinorUnits(), ticketCount, promoCode);
    HoldView enrichedHold =
        new HoldView(
            hold.holdToken(),
            hold.showtimeId(),
            hold.eventId(),
            hold.status(),
            hold.expiresAt(),
            hold.remainingSeconds(),
            hold.splitWarning(),
            hold.subtotalMinorUnits(),
            hold.currency(),
            quote,
            hold.items());
    return new SeatMapView(
        view.showtime(), view.availabilityVersion(), enrichedHold, view.sections(), view.seats());
  }
}
