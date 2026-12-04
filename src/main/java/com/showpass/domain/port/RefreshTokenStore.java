package com.showpass.domain.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for rotating refresh tokens and token-family reuse detection. */
public interface RefreshTokenStore {

  StoredRefreshToken save(
      UUID userId, String tokenHash, UUID familyId, Instant expiresAt, Instant createdAt);

  Optional<StoredRefreshToken> findByTokenHash(String tokenHash);

  void markRotated(UUID tokenId, Instant rotatedAt);

  void revokeFamily(UUID familyId, Instant revokedAt);

  void revokeAllForUser(UUID userId, Instant revokedAt);

  record StoredRefreshToken(
      UUID id,
      UUID userId,
      String tokenHash,
      UUID familyId,
      Instant expiresAt,
      Instant rotatedAt,
      Instant revokedAt) {
    public boolean isRevokedOrRotated() {
      return revokedAt != null || rotatedAt != null;
    }
  }
}
