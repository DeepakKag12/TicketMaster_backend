package com.showpass.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Domain models for dynamic pricing, fee schedules, promo codes, and itemized quotes. */
public final class PricingModels {

  private PricingModels() {}

  public enum FeeType {
    PERCENTAGE_SUBTOTAL,
    FLAT_PER_TICKET,
    FLAT_PER_ORDER,
    TAX_PERCENTAGE
  }

  public enum PromoDiscountType {
    PERCENT,
    FLAT
  }

  public enum QuoteLineKind {
    TICKETS,
    SURGE,
    FEE,
    TAX,
    DISCOUNT
  }

  public record FeeRule(
      UUID id, String code, String label, FeeType feeType, long rateValue, int sortOrder) {}

  public record PromoCodeRecord(
      UUID id,
      String code,
      String description,
      PromoDiscountType discountType,
      long discountValue,
      Long maxDiscountMinor,
      long minOrderMinor,
      UUID eventId,
      Integer maxTotalUses,
      int usedCount,
      int maxUsesPerUser,
      Instant validFrom,
      Instant validUntil,
      boolean active) {}

  public record PricingContext(
      UUID showtimeId,
      UUID eventId,
      boolean highDemand,
      int totalCapacity,
      int remainingCapacity,
      long baseSubtotalMinor,
      int ticketCount,
      String currency) {}

  public record PricingStepResult(
      long adjustedSubtotalMinor,
      long dynamicAdjustmentMinor,
      boolean surgeApplied,
      double surgeMultiplier) {}

  public record PriceQuoteLine(
      String code, String label, QuoteLineKind kind, long amountMinorUnits) {}

  public record PriceQuote(
      String currency,
      int ticketCount,
      long baseSubtotalMinorUnits,
      long dynamicAdjustmentMinorUnits,
      long adjustedSubtotalMinorUnits,
      long discountMinorUnits,
      String promoCode,
      String promoDescription,
      long totalFeesMinorUnits,
      long taxMinorUnits,
      long grandTotalMinorUnits,
      boolean surgeApplied,
      double surgeMultiplier,
      List<PriceQuoteLine> lines) {}
}
