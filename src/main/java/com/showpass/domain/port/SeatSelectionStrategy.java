package com.showpass.domain.port;

import com.showpass.domain.model.SeatHoldModels.HoldAcquisitionPlan;
import com.showpass.domain.model.SeatHoldModels.SeatSelectionCommand;
import com.showpass.domain.model.SeatHoldModels.SeatSelectionMode;

/** Strategy interface (OCP) for manual, best-available, and general-admission seat acquisition. */
public interface SeatSelectionStrategy {

  SeatSelectionMode mode();

  HoldAcquisitionPlan selectAndLock(SeatSelectionCommand command);
}
