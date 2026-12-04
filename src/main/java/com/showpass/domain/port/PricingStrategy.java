package com.showpass.domain.port;

import com.showpass.domain.model.PricingModels.PricingContext;
import com.showpass.domain.model.PricingModels.PricingStepResult;

/** Composable ticket pricing strategy (base, surge, early-bird, etc.). */
public interface PricingStrategy {

  int order();

  PricingStepResult apply(PricingContext context, PricingStepResult current);
}
