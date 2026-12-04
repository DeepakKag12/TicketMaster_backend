package com.showpass.domain.port;

import com.showpass.domain.model.WaitingRoomModels.QueueAdmissionClaims;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Signs and verifies short-lived queue admission tokens. */
public interface QueueTokenSigner {

  String issueAdmissionToken(UUID showtimeId, UUID userId, Instant expiresAt);

  Optional<QueueAdmissionClaims> verifyAdmissionToken(
      String token, UUID expectedShowtimeId, UUID expectedUserId, Instant now);
}
