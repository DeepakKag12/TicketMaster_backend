package com.showpass.application.usecase.demand;

import com.showpass.application.service.pricing.FeeCalculator;
import com.showpass.application.service.pricing.PromoValidationService;
import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.PricingModels.FeeRule;
import com.showpass.domain.model.PricingModels.PriceQuote;
import com.showpass.domain.model.PricingModels.PriceQuoteLine;
import com.showpass.domain.model.PricingModels.PricingContext;
import com.showpass.domain.model.PricingModels.PricingStepResult;
import com.showpass.domain.model.PricingModels.QuoteLineKind;
import com.showpass.domain.model.SeatHoldModels.ShowtimeSalePolicy;
import com.showpass.domain.model.SeatHoldModels.StoredHoldRecord;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.FeeSchedulePort;
import com.showpass.domain.port.PricingStrategy;
import com.showpass.domain.port.SeatHoldStore;
import com.showpass.domain.port.SeatInventory;
import com.showpass.domain.port.SeatInventory.ShowtimeCapacitySummary;
import com.showpass.domain.port.SeatMapReadPort;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/** Computes transparent itemized PriceQuotes for holds or pre-hold selections. */
@Service
public class QuotePriceUseCase {

  private final List<PricingStrategy> pricingStrategies;
  private final FeeSchedulePort feeSchedulePort;
  private final FeeCalculator feeCalculator;
  private final PromoValidationService promoValidationService;
  private final SeatInventory seatInventory;
  private final SeatMapReadPort seatMapReadPort;
  private final SeatHoldStore seatHoldStore;
  private final Authorizer authorizer;

  public QuotePriceUseCase(
      List<PricingStrategy> pricingStrategies,
      FeeSchedulePort feeSchedulePort,
      FeeCalculator feeCalculator,
      PromoValidationService promoValidationService,
      SeatInventory seatInventory,
      SeatMapReadPort seatMapReadPort,
      SeatHoldStore seatHoldStore,
      Authorizer authorizer) {
    this.pricingStrategies =
        pricingStrategies.stream().sorted(Comparator.comparingInt(PricingStrategy::order)).toList();
    this.feeSchedulePort = feeSchedulePort;
    this.feeCalculator = feeCalculator;
    this.promoValidationService = promoValidationService;
    this.seatInventory = seatInventory;
    this.seatMapReadPort = seatMapReadPort;
    this.seatHoldStore = seatHoldStore;
    this.authorizer = authorizer;
  }

  public record QuoteCommand(
      UUID showtimeId,
      String holdToken,
      List<UUID> seatIds,
      UUID sectionId,
      Integer quantity,
      String promoCode) {}

  public PriceQuote quote(QuoteCommand cmd) {
    UUID userId = authorizer.currentPrincipal().map(p -> p.userId()).orElse(null);
    ShowtimeSalePolicy policy =
        seatInventory
            .findShowtimePolicy(cmd.showtimeId())
            .orElseThrow(
                () ->
                    new DomainException(
                        ErrorCode.RESOURCE_NOT_FOUND, "Showtime not found: " + cmd.showtimeId()));

    long baseSubtotalMinor = 0L;
    int ticketCount = 0;
    String effectivePromo = cmd.promoCode();

    if (cmd.holdToken() != null && !cmd.holdToken().isBlank()) {
      StoredHoldRecord hold =
          seatHoldStore
              .findByToken(cmd.holdToken().trim())
              .orElseThrow(
                  () -> new DomainException(ErrorCode.RESOURCE_NOT_FOUND, "Hold not found."));
      baseSubtotalMinor =
          hold.items().stream().mapToLong(i -> i.unitPriceMinorUnits() * i.quantity()).sum();
      ticketCount = hold.items().stream().mapToInt(i -> i.quantity()).sum();
      if (effectivePromo == null && hold.promoCode() != null) {
        effectivePromo = hold.promoCode();
      }
    } else {
      var seatMap =
          seatMapReadPort
              .findSeatMap(cmd.showtimeId(), userId, 10)
              .orElseThrow(
                  () ->
                      new DomainException(
                          ErrorCode.RESOURCE_NOT_FOUND, "Showtime not found: " + cmd.showtimeId()));
      if (cmd.seatIds() != null && !cmd.seatIds().isEmpty()) {
        Map<UUID, Long> priceBySeat =
            seatMap.seats().stream()
                .collect(Collectors.toMap(s -> s.seatId(), s -> s.priceMinorUnits(), (a, b) -> a));
        for (UUID seatId : cmd.seatIds()) {
          Long price = priceBySeat.get(seatId);
          if (price != null) {
            baseSubtotalMinor += price;
            ticketCount++;
          }
        }
      } else if (cmd.sectionId() != null && cmd.quantity() != null && cmd.quantity() > 0) {
        var secOpt =
            seatMap.sections().stream().filter(s -> s.id().equals(cmd.sectionId())).findFirst();
        if (secOpt.isPresent()) {
          baseSubtotalMinor = secOpt.get().basePriceMinorUnits() * cmd.quantity();
          ticketCount = cmd.quantity();
        }
      }
    }

    return buildQuote(policy, userId, baseSubtotalMinor, ticketCount, effectivePromo);
  }

  public PriceQuote buildQuote(
      ShowtimeSalePolicy policy,
      UUID userId,
      long baseSubtotalMinor,
      int ticketCount,
      String promoCode) {
    if (ticketCount <= 0 || baseSubtotalMinor <= 0) {
      return new PriceQuote(
          policy.currency(), 0, 0L, 0L, 0L, 0L, null, null, 0L, 0L, 0L, false, 1.0d, List.of());
    }

    ShowtimeCapacitySummary cap = seatInventory.findShowtimeCapacity(policy.showtimeId());
    PricingContext context =
        new PricingContext(
            policy.showtimeId(),
            policy.eventId(),
            policy.highDemand(),
            cap.totalCapacity(),
            cap.remainingCapacity(),
            baseSubtotalMinor,
            ticketCount,
            policy.currency());

    PricingStepResult step = new PricingStepResult(baseSubtotalMinor, 0L, false, 1.0d);
    for (PricingStrategy strategy : pricingStrategies) {
      step = strategy.apply(context, step);
    }

    List<PriceQuoteLine> lines = new ArrayList<>();
    lines.add(
        new PriceQuoteLine(
            "TICKETS", "Tickets (" + ticketCount + ")", QuoteLineKind.TICKETS, baseSubtotalMinor));
    if (step.surgeApplied() && step.dynamicAdjustmentMinor() > 0) {
      lines.add(
          new PriceQuoteLine(
              "DEMAND_SURGE",
              "High-Demand Pricing (+15%)",
              QuoteLineKind.SURGE,
              step.dynamicAdjustmentMinor()));
    }

    List<FeeRule> feeRules = feeSchedulePort.findActiveRulesForEvent(policy.eventId());
    FeeCalculator.FeeCalculationResult fees =
        feeCalculator.calculate(feeRules, step.adjustedSubtotalMinor(), ticketCount);
    lines.addAll(fees.lines());

    long discountMinor = 0L;
    String appliedCode = null;
    String promoDescription = null;
    if (promoCode != null && !promoCode.isBlank()) {
      var validated =
          promoValidationService.validateAndCompute(
              promoCode, policy.eventId(), userId, step.adjustedSubtotalMinor());
      discountMinor = validated.discountMinor();
      appliedCode = validated.promo().code();
      promoDescription = validated.promo().description();
      if (discountMinor > 0) {
        lines.add(
            new PriceQuoteLine(
                "PROMO_" + appliedCode,
                "Promo (" + appliedCode + ")",
                QuoteLineKind.DISCOUNT,
                -discountMinor));
      }
    }

    long grandTotal =
        Math.max(
            0L,
            step.adjustedSubtotalMinor() + fees.totalFeesMinor() + fees.taxMinor() - discountMinor);

    return new PriceQuote(
        policy.currency(),
        ticketCount,
        baseSubtotalMinor,
        step.dynamicAdjustmentMinor(),
        step.adjustedSubtotalMinor(),
        discountMinor,
        appliedCode,
        promoDescription,
        fees.totalFeesMinor(),
        fees.taxMinor(),
        grandTotal,
        step.surgeApplied(),
        step.surgeMultiplier(),
        List.copyOf(lines));
  }
}
