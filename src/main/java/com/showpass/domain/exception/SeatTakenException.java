package com.showpass.domain.exception;

import com.showpass.domain.model.SeatHoldModels.SuggestedAlternative;
import java.util.List;
import java.util.UUID;

/** Conflict exception raised when requested seats or GA capacity are held/sold concurrently. */
public class SeatTakenException extends DomainException {

  private final List<UUID> unavailableSeatIds;
  private final List<SuggestedAlternative> suggestedAlternatives;

  public SeatTakenException(
      ErrorCode errorCode,
      String message,
      List<UUID> unavailableSeatIds,
      List<SuggestedAlternative> suggestedAlternatives) {
    super(errorCode, message);
    this.unavailableSeatIds =
        unavailableSeatIds == null ? List.of() : List.copyOf(unavailableSeatIds);
    this.suggestedAlternatives =
        suggestedAlternatives == null ? List.of() : List.copyOf(suggestedAlternatives);
  }

  public List<UUID> unavailableSeatIds() {
    return unavailableSeatIds;
  }

  public List<SuggestedAlternative> suggestedAlternatives() {
    return suggestedAlternatives;
  }
}
