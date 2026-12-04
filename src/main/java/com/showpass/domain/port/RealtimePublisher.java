package com.showpass.domain.port;

import com.showpass.domain.model.SeatHoldModels.SeatDeltaBatch;

/** Multi-instance real-time publisher delivering versioned seat delta batches to clients. */
public interface RealtimePublisher {

  void publishSeatDelta(SeatDeltaBatch batch);
}
