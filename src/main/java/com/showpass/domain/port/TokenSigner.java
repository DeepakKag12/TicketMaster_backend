package com.showpass.domain.port;

import com.showpass.domain.model.AuthenticatedPrincipal;
import com.showpass.domain.model.Role;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Port for signing and verifying short-lived JWT access tokens. */
public interface TokenSigner {

  SignedToken issueAccessToken(AuthenticatedPrincipal principal);

  Optional<VerifiedToken> verifyAccessToken(String token);

  record SignedToken(String token, String jti, Instant expiresAt, long expiresInSeconds) {}

  record VerifiedToken(
      UUID userId, String email, Role role, String jti, Instant issuedAt, Instant expiresAt) {}
}
