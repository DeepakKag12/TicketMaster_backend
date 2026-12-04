package com.showpass.application.service.pricing;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.PricingModels.PromoCodeRecord;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.DiscountStrategy;
import com.showpass.domain.port.PromoCodePort;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Validates promo code eligibility and computes minor-unit discount via DiscountStrategy. */
@Service
public class PromoValidationService {

  public record ValidatedPromo(PromoCodeRecord promo, long discountMinor) {}

  private final PromoCodePort promoCodePort;
  private final List<DiscountStrategy> discountStrategies;
  private final Clock clock;

  public PromoValidationService(
      PromoCodePort promoCodePort, List<DiscountStrategy> discountStrategies, Clock clock) {
    this.promoCodePort = promoCodePort;
    this.discountStrategies = discountStrategies;
    this.clock = clock;
  }

  public ValidatedPromo validateAndCompute(
      String rawCode, UUID eventId, UUID userId, long adjustedSubtotalMinor) {
    if (rawCode == null || rawCode.isBlank()) {
      throw new DomainException(ErrorCode.PROMO_INVALID, "Please enter a promo code.");
    }
    PromoCodeRecord promo =
        promoCodePort
            .findByNormalizedCode(rawCode)
            .filter(PromoCodeRecord::active)
            .orElseThrow(
                () ->
                    new DomainException(
                        ErrorCode.PROMO_INVALID, "Promo code not found or inactive."));

    Instant now = clock.now();
    if (now.isBefore(promo.validFrom()) || now.isAfter(promo.validUntil())) {
      throw new DomainException(
          ErrorCode.PROMO_EXPIRED, "This promo code has expired or is not active yet.");
    }
    if (promo.eventId() != null && !promo.eventId().equals(eventId)) {
      throw new DomainException(
          ErrorCode.PROMO_NOT_APPLICABLE, "This promo code does not apply to this event.");
    }
    if (promo.maxTotalUses() != null && promo.usedCount() >= promo.maxTotalUses()) {
      throw new DomainException(
          ErrorCode.PROMO_EXHAUSTED, "This promo code has reached its redemption limit.");
    }
    if (userId != null
        && promoCodePort.countUserRedemptions(promo.id(), userId) >= promo.maxUsesPerUser()) {
      throw new DomainException(
          ErrorCode.PROMO_USER_LIMIT_REACHED, "You have already used this promo code.");
    }
    if (adjustedSubtotalMinor < promo.minOrderMinor()) {
      long minRupees = promo.minOrderMinor() / 100L;
      throw new DomainException(
          ErrorCode.PROMO_MIN_ORDER_NOT_MET,
          "Minimum ticket subtotal of ₹" + minRupees + " required for " + promo.code() + ".");
    }

    DiscountStrategy strategy =
        discountStrategies.stream()
            .filter(s -> s.supports(promo.discountType()))
            .findFirst()
            .orElseThrow(
                () ->
                    new IllegalStateException(
                        "No DiscountStrategy registered for " + promo.discountType()));

    long discountMinor = strategy.computeDiscountMinor(promo, adjustedSubtotalMinor);
    return new ValidatedPromo(promo, discountMinor);
  }
}
