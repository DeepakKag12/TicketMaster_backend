package com.showpass.application.service.pricing;

import com.showpass.domain.model.PricingModels.PromoCodeRecord;
import com.showpass.domain.model.PricingModels.PromoDiscountType;
import com.showpass.domain.port.DiscountStrategy;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;

/** Percentage promo calculation (discountValue in basis points) with optional max cap. */
@Component
public class PercentageDiscountStrategy implements DiscountStrategy {

  private static final BigDecimal BPS_DIVISOR = BigDecimal.valueOf(10_000);

  @Override
  public boolean supports(PromoDiscountType type) {
    return type == PromoDiscountType.PERCENT;
  }

  @Override
  public long computeDiscountMinor(PromoCodeRecord promo, long adjustedSubtotalMinor) {
    if (adjustedSubtotalMinor <= 0) {
      return 0L;
    }
    long raw =
        BigDecimal.valueOf(adjustedSubtotalMinor)
            .multiply(BigDecimal.valueOf(promo.discountValue()))
            .divide(BPS_DIVISOR, 0, RoundingMode.HALF_UP)
            .longValue();
    long capped = promo.maxDiscountMinor() != null ? Math.min(raw, promo.maxDiscountMinor()) : raw;
    return Math.min(capped, adjustedSubtotalMinor);
  }
}
