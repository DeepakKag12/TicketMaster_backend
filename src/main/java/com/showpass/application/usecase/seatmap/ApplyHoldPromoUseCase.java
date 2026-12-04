package com.showpass.application.usecase.seatmap;

import com.showpass.application.usecase.demand.QuotePriceUseCase;
import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.PricingModels.PriceQuote;
import com.showpass.domain.model.SeatHoldModels.HeldItemView;
import com.showpass.domain.model.SeatHoldModels.HoldStatus;
import com.showpass.domain.model.SeatHoldModels.HoldView;
import com.showpass.domain.model.SeatHoldModels.ShowtimeSalePolicy;
import com.showpass.domain.model.SeatHoldModels.StoredHoldRecord;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.SeatHoldStore;
import com.showpass.domain.port.SeatInventory;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Applies or removes a promo code on an active hold and updates its persisted quote snapshot. */
@Service
public class ApplyHoldPromoUseCase {

  private final SeatHoldStore seatHoldStore;
  private final SeatInventory seatInventory;
  private final QuotePriceUseCase quotePriceUseCase;
  private final Authorizer authorizer;
  private final Clock clock;

  public ApplyHoldPromoUseCase(
      SeatHoldStore seatHoldStore,
      SeatInventory seatInventory,
      QuotePriceUseCase quotePriceUseCase,
      Authorizer authorizer,
      Clock clock) {
    this.seatHoldStore = seatHoldStore;
    this.seatInventory = seatInventory;
    this.quotePriceUseCase = quotePriceUseCase;
    this.authorizer = authorizer;
    this.clock = clock;
  }

  @Transactional
  public HoldView execute(String holdToken, String promoCode) {
    StoredHoldRecord hold =
        seatHoldStore
            .findByToken(holdToken)
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Seat hold not found."));
    authorizer.requireOwnershipOrAdmin(hold.userId());

    Instant now = clock.now();
    if (hold.status() != HoldStatus.ACTIVE || !hold.expiresAt().isAfter(now)) {
      throw new DomainException(ErrorCode.HOLD_EXPIRED, "Your seat hold has expired.");
    }

    ShowtimeSalePolicy policy =
        seatInventory
            .findShowtimePolicy(hold.showtimeId())
            .orElseThrow(
                () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Showtime not found."));

    long subtotal =
        hold.items().stream().mapToLong(i -> i.unitPriceMinorUnits() * i.quantity()).sum();
    int ticketCount = hold.items().stream().mapToInt(HeldItemView::quantity).sum();
    String currency = hold.items().isEmpty() ? "INR" : hold.items().get(0).currency();

    PriceQuote quote =
        quotePriceUseCase.buildQuote(policy, hold.userId(), subtotal, ticketCount, promoCode);
    seatHoldStore.updateHoldQuote(hold.holdId(), quote);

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
        quote,
        hold.items());
  }
}
