package com.showpass.domain.port;

import java.time.Instant;
import java.util.UUID;

/** Distributed revocation store for short-lived access tokens and logout-everywhere watermarks. */
public interface TokenRevocationStore {

  void revokeAccessToken(String jti, Instant expiresAt);

  boolean isAccessTokenRevoked(String jti);

  void revokeAllUserTokensBefore(UUID userId, Instant cutoff);

  boolean isUserTokenRevokedBefore(UUID userId, Instant issuedAt);
}
