package com.showpass.application.service.pricing;

import com.showpass.domain.model.PricingModels.PricingContext;
import com.showpass.domain.model.PricingModels.PricingStepResult;
import com.showpass.domain.port.PricingStrategy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/**
 * Applies a transparent, capped 1.15x demand surge when remaining inventory drops below threshold
 * (< 25% remaining, or < 50% for high-demand drops).
 */
@Component
public class DemandSurgePricingStrategy implements PricingStrategy {

  private static final BigDecimal SURGE_RATE_BPS = BigDecimal.valueOf(1500); // +15%
  private static final BigDecimal BPS_DIVISOR = BigDecimal.valueOf(10_000);

  @Override
  public int order() {
    return 20;
  }

  @Override
  public PricingStepResult apply(PricingContext context, PricingStepResult current) {
    if (context.totalCapacity() <= 0 || current.adjustedSubtotalMinor() <= 0) {
      return current;
    }
    double remainingRatio = (double) context.remainingCapacity() / context.totalCapacity();
    boolean triggerSurge =
        (context.highDemand() && remainingRatio < 0.50d) || remainingRatio < 0.25d;
    if (!triggerSurge) {
      return current;
    }
    long rawSurge =
        BigDecimal.valueOf(current.adjustedSubtotalMinor())
            .multiply(SURGE_RATE_BPS)
            .divide(BPS_DIVISOR, 0, RoundingMode.HALF_UP)
            .longValue();
    // Round to nearest whole rupee (100 minor units) for clean display
    long roundedSurge = ((rawSurge + 50L) / 100L) * 100L;
    return new PricingStepResult(
        current.adjustedSubtotalMinor() + roundedSurge,
        current.dynamicAdjustmentMinor() + roundedSurge,
        roundedSurge > 0,
        1.15d);
  }
}
