package com.showpass.domain.port;

import com.showpass.domain.model.SeatHoldModels.IdempotencySnapshot;
import java.util.Optional;
import java.util.UUID;

/** Persistent Idempotency-Key store guaranteeing at-most-once mutations. */
public interface IdempotencyStore {

  Optional<IdempotencySnapshot> find(String scopedKey);

  void save(
      String scopedKey,
      UUID userId,
      String requestHash,
      int responseStatus,
      String responseBodyJson);
}
