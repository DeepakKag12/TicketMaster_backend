package com.showpass.domain.port;

import com.showpass.domain.model.PricingModels.PriceQuote;
import com.showpass.domain.model.SeatHoldModels.ExpiredHoldCandidate;
import com.showpass.domain.model.SeatHoldModels.HeldItemView;
import com.showpass.domain.model.SeatHoldModels.HoldStatus;
import com.showpass.domain.model.SeatHoldModels.StoredHoldRecord;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for temporary seat_holds and hold_items. */
public interface SeatHoldStore {

  UUID createHold(
      String holdToken,
      UUID userId,
      UUID showtimeId,
      boolean splitWarning,
      Instant expiresAt,
      String deviceFingerprint,
      PriceQuote priceQuote,
      List<HeldItemView> items);

  void updateHoldQuote(UUID holdId, PriceQuote priceQuote);

  Optional<StoredHoldRecord> findByToken(String holdToken);

  Optional<StoredHoldRecord> findActiveByUserAndShowtime(UUID userId, UUID showtimeId, Instant now);

  /** Transitions hold status conditionally; returns true if transition occurred. */
  boolean transitionStatus(
      UUID holdId, HoldStatus expectedCurrent, HoldStatus nextStatus, Instant now);

  /** Claims a batch of expired ACTIVE holds safely with FOR UPDATE SKIP LOCKED. */
  List<ExpiredHoldCandidate> lockExpiredActiveHolds(Instant now, int batchSize);
}
