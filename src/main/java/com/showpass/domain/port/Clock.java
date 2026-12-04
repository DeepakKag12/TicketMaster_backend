package com.showpass.domain.port;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Abstraction over system time so domain and application logic remains deterministic in tests. */
public interface Clock {

  Instant now();

  default ZoneId utcZone() {
    return ZoneId.of("UTC");
  }

  default LocalDate todayIn(ZoneId zone) {
    return now().atZone(zone).toLocalDate();
  }
}
