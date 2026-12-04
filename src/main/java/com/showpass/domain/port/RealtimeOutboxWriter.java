package com.showpass.domain.port;

import com.showpass.domain.model.SeatHoldModels.OutboxEventType;
import com.showpass.domain.model.SeatHoldModels.SeatDeltaItem;
import java.util.List;
import java.util.UUID;

/** Transactional outbox writer invoked within the same DB transaction as seat inventory updates. */
public interface RealtimeOutboxWriter {

  void append(
      UUID showtimeId, long showVersion, OutboxEventType eventType, List<SeatDeltaItem> items);
}
