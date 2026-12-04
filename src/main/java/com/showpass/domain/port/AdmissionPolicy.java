package com.showpass.domain.port;

import java.util.UUID;

/** Policy controlling how many waiting-room users are admitted per wave. */
public interface AdmissionPolicy {

  int computeBatchSize(UUID showtimeId, long waitingCount, int configuredBatchSize);
}
