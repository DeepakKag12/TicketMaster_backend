package com.showpass.application.usecase.demand;

import com.showpass.domain.port.AdmissionPolicy;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Default fixed-batch admission policy admitting up to configuredBatchSize users per wave. */
@Component
public class FixedBatchAdmissionPolicy implements AdmissionPolicy {

  @Override
  public int computeBatchSize(UUID showtimeId, long waitingCount, int configuredBatchSize) {
    if (waitingCount <= 0 || configuredBatchSize <= 0) {
      return 0;
    }
    return (int) Math.min(waitingCount, configuredBatchSize);
  }
}
