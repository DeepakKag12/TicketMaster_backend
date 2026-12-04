package com.showpass.domain.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for single-use password reset tokens and linked OAuth identities. */
public interface AuthTokenStore {

  void savePasswordResetToken(UUID userId, String tokenHash, Instant expiresAt);

  Optional<ResetTokenRecord> findPasswordResetToken(String tokenHash);

  void markPasswordResetTokenUsed(UUID tokenId, Instant usedAt);

  Optional<UUID> findUserIdByOAuth(String provider, String providerUserId);

  void linkOAuthAccount(UUID userId, String provider, String providerUserId, String email);

  record ResetTokenRecord(
      UUID id, UUID userId, String tokenHash, Instant expiresAt, Instant usedAt) {}
}
