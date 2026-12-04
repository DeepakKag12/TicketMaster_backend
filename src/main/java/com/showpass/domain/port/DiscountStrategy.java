package com.showpass.domain.port;

import com.showpass.domain.model.PricingModels.PromoCodeRecord;
import com.showpass.domain.model.PricingModels.PromoDiscountType;

/** Strategy for computing promo code discount in minor units. */
public interface DiscountStrategy {

  boolean supports(PromoDiscountType type);

  long computeDiscountMinor(PromoCodeRecord promo, long adjustedSubtotalMinor);
}
