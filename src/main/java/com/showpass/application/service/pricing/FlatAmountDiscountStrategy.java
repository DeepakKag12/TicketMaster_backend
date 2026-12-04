package com.showpass.application.service.pricing;

import com.showpass.domain.model.PricingModels.PromoCodeRecord;
import com.showpass.domain.model.PricingModels.PromoDiscountType;
import com.showpass.domain.port.DiscountStrategy;
import org.springframework.stereotype.Component;

/** Flat amount promo calculation capped at the ticket subtotal. */
@Component
public class FlatAmountDiscountStrategy implements DiscountStrategy {

  @Override
  public boolean supports(PromoDiscountType type) {
    return type == PromoDiscountType.FLAT;
  }

  @Override
  public long computeDiscountMinor(PromoCodeRecord promo, long adjustedSubtotalMinor) {
    if (adjustedSubtotalMinor <= 0) {
      return 0L;
    }
    return Math.min(promo.discountValue(), adjustedSubtotalMinor);
  }
}
