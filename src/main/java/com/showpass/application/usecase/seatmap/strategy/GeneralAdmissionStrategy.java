package com.showpass.application.usecase.seatmap.strategy;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.model.SeatHoldModels.HoldAcquisitionPlan;
import com.showpass.domain.model.SeatHoldModels.OutboxEventType;
import com.showpass.domain.model.SeatHoldModels.SeatSelectionCommand;
import com.showpass.domain.model.SeatHoldModels.SeatSelectionMode;
import com.showpass.domain.port.SeatInventory;
import com.showpass.domain.port.SeatInventory.GaReservationResult;
import com.showpass.domain.port.SeatSelectionStrategy;
import java.util.List;
import org.springframework.stereotype.Component;

/** Reserves General Admission tickets using an atomic PostgreSQL capacity guard counter. */
@Component
public class GeneralAdmissionStrategy implements SeatSelectionStrategy {

  private final SeatInventory seatInventory;

  public GeneralAdmissionStrategy(SeatInventory seatInventory) {
    this.seatInventory = seatInventory;
  }

  @Override
  public SeatSelectionMode mode() {
    return SeatSelectionMode.GENERAL_ADMISSION;
  }

  @Override
  public HoldAcquisitionPlan selectAndLock(SeatSelectionCommand command) {
    if (command.sectionId() == null) {
      throw new DomainException(
          ErrorCode.VALIDATION_ERROR, "sectionId is required for GENERAL_ADMISSION holds.");
    }
    int qty = command.quantity() == null ? 0 : command.quantity();
    if (qty < 1) {
      throw new DomainException(ErrorCode.VALIDATION_ERROR, "Quantity must be at least 1.");
    }

    GaReservationResult result =
        seatInventory.reserveGeneralAdmission(command.showtimeId(), command.sectionId(), qty);

    return new HoldAcquisitionPlan(
        List.of(result.item()),
        List.of(),
        false,
        OutboxEventType.GA_UPDATED,
        result.remainingAfter());
  }
}
