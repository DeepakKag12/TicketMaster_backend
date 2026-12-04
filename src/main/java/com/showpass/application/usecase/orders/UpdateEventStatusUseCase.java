package com.showpass.application.usecase.orders;

import com.showpass.domain.model.EventStatus;
import com.showpass.domain.model.Role;
import com.showpass.domain.model.ShowtimeStatus;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.SeatInventory;
import java.util.UUID;
import org.jobrunr.scheduling.JobScheduler;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Transitions event status and enqueues bulk cancellation refunds via JobRunr. */
@Service
public class UpdateEventStatusUseCase {

  private final SeatInventory seatInventory;
  private final BulkEventCancellationService cancellationService;
  private final ObjectProvider<JobScheduler> jobSchedulerProvider;
  private final Authorizer authorizer;

  public UpdateEventStatusUseCase(
      SeatInventory seatInventory,
      BulkEventCancellationService cancellationService,
      ObjectProvider<JobScheduler> jobSchedulerProvider,
      Authorizer authorizer) {
    this.seatInventory = seatInventory;
    this.cancellationService = cancellationService;
    this.jobSchedulerProvider = jobSchedulerProvider;
    this.authorizer = authorizer;
  }

  @Transactional
  public void execute(UUID eventId, EventStatus nextStatus) {
    authorizer.requireRole(Role.ORGANIZER, Role.ADMIN);
    ShowtimeStatus showtimeStatus =
        switch (nextStatus) {
          case CANCELLED -> ShowtimeStatus.CANCELLED;
          case POSTPONED -> ShowtimeStatus.POSTPONED;
          case SOLD_OUT -> ShowtimeStatus.SOLD_OUT;
          default -> ShowtimeStatus.ON_SALE;
        };
    seatInventory.updateEventAndShowtimesStatus(eventId, nextStatus.name(), showtimeStatus.name());
    if (nextStatus == EventStatus.CANCELLED) {
      JobScheduler scheduler = jobSchedulerProvider.getIfAvailable();
      if (scheduler != null) {
        scheduler.enqueue(() -> cancellationService.refundAllConfirmedOrders(eventId));
      } else {
        cancellationService.refundAllConfirmedOrders(eventId);
      }
    }
  }
}
