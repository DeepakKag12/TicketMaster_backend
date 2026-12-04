package com.showpass.domain.port;

import com.showpass.domain.model.DeliveryModels.EventSaleStatus;
import com.showpass.domain.model.DeliveryModels.PresaleStage;
import com.showpass.domain.model.DeliveryModels.PresaleValidationResult;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Port for presale stage management, validation, and atomic redemption. */
public interface PresaleStore {

  List<PresaleStage> listStagesForEvent(UUID eventId);

  PresaleStage createStage(
      UUID eventId,
      String name,
      String stageType,
      Instant startsAt,
      Instant endsAt,
      Integer ticketLimitOverride,
      List<String> codes,
      int maxUsesPerCode,
      int perUserLimit);

  EventSaleStatus getEventSaleStatus(UUID eventId);

  PresaleValidationResult validateCode(UUID eventId, UUID userId, String code);

  /**
   * Checks whether the event is currently purchasable by the user (either general on-sale has
   * started OR a valid presale code was supplied and redeemed atomically). Returns effective
   * per-order ticket limit override if any.
   */
  OptionalLimit enforceSaleWindowAndRedeemIfPresale(
      UUID eventId, UUID userId, String presaleCode, String holdToken, int ticketCount);

  record OptionalLimit(Integer ticketLimitOverride) {}
}
