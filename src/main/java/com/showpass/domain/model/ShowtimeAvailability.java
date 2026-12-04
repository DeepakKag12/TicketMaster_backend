package com.showpass.domain.model;

public enum ShowtimeAvailability {
  AVAILABLE,
  FILLING_FAST,
  SOLD_OUT;

  public static ShowtimeAvailability classify(
      ShowtimeStatus status, int availableSeats, int totalSeats) {
    if (status == ShowtimeStatus.SOLD_OUT
        || status == ShowtimeStatus.CANCELLED
        || status == ShowtimeStatus.POSTPONED
        || availableSeats <= 0) {
      return SOLD_OUT;
    }
    if (totalSeats > 0 && (availableSeats * 100.0 / totalSeats) < 30.0) {
      return FILLING_FAST;
    }
    return AVAILABLE;
  }
}
