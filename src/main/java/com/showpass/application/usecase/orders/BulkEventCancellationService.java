package com.showpass.application.usecase.orders;

import com.showpass.domain.port.OrderStore;
import java.util.List;
import java.util.UUID;
import org.jobrunr.jobs.annotations.Job;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/** JobRunr-executed bulk refund processor for cancelled events. */
@Service
public class BulkEventCancellationService {

  private static final Logger log = LoggerFactory.getLogger(BulkEventCancellationService.class);

  private final OrderStore orderStore;
  private final RefundOrderUseCase refundOrderUseCase;

  public BulkEventCancellationService(
      OrderStore orderStore, RefundOrderUseCase refundOrderUseCase) {
    this.orderStore = orderStore;
    this.refundOrderUseCase = refundOrderUseCase;
  }

  @Job(name = "Bulk refund confirmed orders for cancelled event")
  public void refundAllConfirmedOrders(UUID eventId) {
    List<UUID> orderIds = orderStore.findConfirmedOrderIdsForEvent(eventId);
    log.info("Refunding {} confirmed orders for cancelled event {}", orderIds.size(), eventId);
    for (UUID orderId : orderIds) {
      refundOrderUseCase.refundFullForCancellation(orderId);
    }
  }
}
