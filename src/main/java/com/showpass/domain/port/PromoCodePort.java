package com.showpass.domain.port;

import com.showpass.domain.model.PricingModels.PromoCodeRecord;
import java.util.Optional;
import java.util.UUID;

/** Reads promo codes and tracks user redemption counts. */
public interface PromoCodePort {

  Optional<PromoCodeRecord> findByNormalizedCode(String code);

  int countUserRedemptions(UUID promoCodeId, UUID userId);

  void recordRedemption(String code, UUID userId, UUID orderId, long discountMinor);
}
