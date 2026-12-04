package com.showpass.application.service.pricing;

import com.showpass.domain.model.PricingModels.FeeRule;
import com.showpass.domain.model.PricingModels.FeeType;
import com.showpass.domain.model.PricingModels.PriceQuoteLine;
import com.showpass.domain.model.PricingModels.QuoteLineKind;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/** Composable integer-minor-unit fee and GST calculator. */
@Service
public class FeeCalculator {

  private static final BigDecimal BPS_DIVISOR = BigDecimal.valueOf(10_000);

  public record FeeCalculationResult(
      long totalFeesMinor, long taxMinor, List<PriceQuoteLine> lines) {}

  public FeeCalculationResult calculate(
      List<FeeRule> rules, long adjustedSubtotalMinor, int ticketCount) {
    if (ticketCount <= 0 || adjustedSubtotalMinor <= 0) {
      return new FeeCalculationResult(0L, 0L, List.of());
    }
    List<PriceQuoteLine> feeLines = new ArrayList<>();
    long totalFees = 0L;
    long taxMinor = 0L;

    for (FeeRule rule : rules) {
      if (rule.feeType() == FeeType.TAX_PERCENTAGE) {
        continue;
      }
      long amount =
          switch (rule.feeType()) {
            case PERCENTAGE_SUBTOTAL -> multiplyBps(adjustedSubtotalMinor, rule.rateValue());
            case FLAT_PER_TICKET -> rule.rateValue() * ticketCount;
            case FLAT_PER_ORDER -> rule.rateValue();
            case TAX_PERCENTAGE -> 0L;
          };
      if (amount > 0) {
        totalFees += amount;
        feeLines.add(new PriceQuoteLine(rule.code(), rule.label(), QuoteLineKind.FEE, amount));
      }
    }

    for (FeeRule rule : rules) {
      if (rule.feeType() != FeeType.TAX_PERCENTAGE) {
        continue;
      }
      long tax = multiplyBps(totalFees, rule.rateValue());
      if (tax > 0) {
        taxMinor += tax;
        feeLines.add(new PriceQuoteLine(rule.code(), rule.label(), QuoteLineKind.TAX, tax));
      }
    }

    return new FeeCalculationResult(totalFees, taxMinor, List.copyOf(feeLines));
  }

  private static long multiplyBps(long baseMinor, long bps) {
    return BigDecimal.valueOf(baseMinor)
        .multiply(BigDecimal.valueOf(bps))
        .divide(BPS_DIVISOR, 0, RoundingMode.HALF_UP)
        .longValue();
  }
}
