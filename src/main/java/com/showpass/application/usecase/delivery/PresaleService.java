package com.showpass.application.usecase.delivery;

import com.showpass.domain.model.DeliveryModels.EventSaleStatus;
import com.showpass.domain.model.DeliveryModels.PresaleValidationResult;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.PresaleStore;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Public & authenticated presale status and code validation service. */
@Service
public class PresaleService {

  private final PresaleStore presaleStore;
  private final Authorizer authorizer;

  public PresaleService(PresaleStore presaleStore, Authorizer authorizer) {
    this.presaleStore = presaleStore;
    this.authorizer = authorizer;
  }

  public EventSaleStatus getSaleStatus(UUID eventId) {
    return presaleStore.getEventSaleStatus(eventId);
  }

  public PresaleValidationResult validateCode(UUID eventId, String code) {
    UUID userId = authorizer.currentPrincipal().map(p -> p.userId()).orElse(null);
    return presaleStore.validateCode(eventId, userId, code);
  }
}
