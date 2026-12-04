package com.showpass.domain.vo;

import java.util.Objects;
import java.util.UUID;

/** Value object identifying a physical seat within a venue section. */
public record SeatRef(UUID sectionId, String rowLabel, String seatNumber) {

  public SeatRef {
    Objects.requireNonNull(sectionId, "sectionId must not be null");
    if (rowLabel == null || rowLabel.isBlank()) {
      throw new IllegalArgumentException("rowLabel must not be blank");
    }
    if (seatNumber == null || seatNumber.isBlank()) {
      throw new IllegalArgumentException("seatNumber must not be blank");
    }
    rowLabel = rowLabel.trim();
    seatNumber = seatNumber.trim();
  }

  public String displayLabel() {
    return rowLabel + "-" + seatNumber;
  }
}
