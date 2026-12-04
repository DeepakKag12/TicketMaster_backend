package com.showpass.application.service.pricing;

import com.showpass.domain.model.PricingModels.PricingContext;
import com.showpass.domain.model.PricingModels.PricingStepResult;
import com.showpass.domain.port.PricingStrategy;
import org.springframework.stereotype.Component;

/** First stage in the pricing chain: establishes the base ticket subtotal. */
@Component
public class BaseTierPricingStrategy implements PricingStrategy {

  @Override
  public int order() {
    return 10;
  }

  @Override
  public PricingStepResult apply(PricingContext context, PricingStepResult current) {
    return new PricingStepResult(context.baseSubtotalMinor(), 0L, false, 1.0);
  }
}
