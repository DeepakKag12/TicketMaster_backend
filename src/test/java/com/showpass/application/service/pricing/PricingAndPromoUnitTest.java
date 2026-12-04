package com.showpass.application.service.pricing;

import static org.assertj.core.api.Assertions.assertThat;

import com.showpass.application.usecase.demand.FixedBatchAdmissionPolicy;
import com.showpass.domain.model.PricingModels.FeeRule;
import com.showpass.domain.model.PricingModels.FeeType;
import com.showpass.domain.model.PricingModels.PricingContext;
import com.showpass.domain.model.PricingModels.PricingStepResult;
import com.showpass.domain.model.PricingModels.PromoCodeRecord;
import com.showpass.domain.model.PricingModels.PromoDiscountType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PricingAndPromoUnitTest {

  @Test
  void demandSurgeApplies15PercentWhenRemainingBelowThreshold() {
    DemandSurgePricingStrategy surge = new DemandSurgePricingStrategy();
    PricingContext lowStock =
        new PricingContext(
            UUID.randomUUID(), UUID.randomUUID(), false, 100, 20, 500_000L, 2, "INR");
    PricingStepResult afterLow =
        surge.apply(lowStock, new PricingStepResult(500_000L, 0L, false, 1.0d));
    assertThat(afterLow.surgeApplied()).isTrue();
    assertThat(afterLow.dynamicAdjustmentMinor()).isEqualTo(75_000L);
    assertThat(afterLow.adjustedSubtotalMinor()).isEqualTo(575_000L);

    PricingContext healthyStock =
        new PricingContext(
            UUID.randomUUID(), UUID.randomUUID(), false, 100, 80, 500_000L, 2, "INR");
    PricingStepResult afterHealthy =
        surge.apply(healthyStock, new PricingStepResult(500_000L, 0L, false, 1.0d));
    assertThat(afterHealthy.surgeApplied()).isFalse();
    assertThat(afterHealthy.adjustedSubtotalMinor()).isEqualTo(500_000L);
  }

  @Test
  void feeCalculatorComputesIntegerMinorUnitFeesAnd18PercentGstOnFees() {
    FeeCalculator calculator = new FeeCalculator();
    List<FeeRule> rules =
        List.of(
            new FeeRule(
                UUID.randomUUID(),
                "CONVENIENCE_FEE",
                "Convenience Fee (10%)",
                FeeType.PERCENTAGE_SUBTOTAL,
                1000L,
                10),
            new FeeRule(
                UUID.randomUUID(),
                "FACILITY_FEE",
                "Venue Facility Charge",
                FeeType.FLAT_PER_TICKET,
                4000L,
                20),
            new FeeRule(
                UUID.randomUUID(),
                "PROCESSING_FEE",
                "Order Processing Fee",
                FeeType.FLAT_PER_ORDER,
                2500L,
                30),
            new FeeRule(
                UUID.randomUUID(), "GST", "GST (18% on Fees)", FeeType.TAX_PERCENTAGE, 1800L, 40));

    // 2 tickets @ ₹1,000 = ₹2,000 (200_000 minor)
    // Fees = 20_000 (10%) + 8_000 (2 * 4_000) + 2_500 = 30_500
    // GST = 18% of 30_500 = 5_490
    var res = calculator.calculate(rules, 200_000L, 2);
    assertThat(res.totalFeesMinor()).isEqualTo(30_500L);
    assertThat(res.taxMinor()).isEqualTo(5_490L);
    assertThat(res.lines()).hasSize(4);
  }

  @Test
  void discountStrategiesRespectMaxCapAndSubtotalFloor() {
    PercentageDiscountStrategy percent = new PercentageDiscountStrategy();
    FlatAmountDiscountStrategy flat = new FlatAmountDiscountStrategy();

    PromoCodeRecord welcome10 =
        new PromoCodeRecord(
            UUID.randomUUID(),
            "WELCOME10",
            "10% off up to ₹500",
            PromoDiscountType.PERCENT,
            1000L,
            50_000L,
            100_000L,
            null,
            null,
            0,
            2,
            Instant.now().minusSeconds(60),
            Instant.now().plusSeconds(3600),
            true);

    // 10% of ₹8,000 (800_000) = ₹800 -> capped at ₹500 (50_000)
    assertThat(percent.computeDiscountMinor(welcome10, 800_000L)).isEqualTo(50_000L);
    // 10% of ₹2,000 (200_000) = ₹200 (20_000)
    assertThat(percent.computeDiscountMinor(welcome10, 200_000L)).isEqualTo(20_000L);

    PromoCodeRecord flat500 =
        new PromoCodeRecord(
            UUID.randomUUID(),
            "SHOWPASS500",
            "Flat ₹500 off",
            PromoDiscountType.FLAT,
            50_000L,
            null,
            300_000L,
            null,
            200,
            0,
            1,
            Instant.now().minusSeconds(60),
            Instant.now().plusSeconds(3600),
            true);
    assertThat(flat.computeDiscountMinor(flat500, 350_000L)).isEqualTo(50_000L);
    assertThat(flat.computeDiscountMinor(flat500, 30_000L)).isEqualTo(30_000L);
  }

  @Test
  void fixedBatchAdmissionPolicyCapsAtWaitingCount() {
    FixedBatchAdmissionPolicy policy = new FixedBatchAdmissionPolicy();
    UUID showtimeId = UUID.randomUUID();
    assertThat(policy.computeBatchSize(showtimeId, 0, 25)).isZero();
    assertThat(policy.computeBatchSize(showtimeId, 10, 25)).isEqualTo(10);
    assertThat(policy.computeBatchSize(showtimeId, 100, 25)).isEqualTo(25);
  }
}
