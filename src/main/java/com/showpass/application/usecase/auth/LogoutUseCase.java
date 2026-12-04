package com.showpass.application.usecase.auth;

import com.showpass.application.service.OpaqueTokenSupport;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.RefreshTokenStore;
import com.showpass.domain.port.TokenRevocationStore;
import com.showpass.domain.port.TokenSigner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Revokes the caller's current refresh token family and access token JTI. */
@Service
public class LogoutUseCase {

  private final RefreshTokenStore refreshTokenStore;
  private final TokenSigner tokenSigner;
  private final TokenRevocationStore revocationStore;
  private final Clock clock;

  public LogoutUseCase(
      RefreshTokenStore refreshTokenStore,
      TokenSigner tokenSigner,
      TokenRevocationStore revocationStore,
      Clock clock) {
    this.refreshTokenStore = refreshTokenStore;
    this.tokenSigner = tokenSigner;
    this.revocationStore = revocationStore;
    this.clock = clock;
  }

  @Transactional
  public void execute(String rawRefreshToken, String bearerToken) {
    if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
      String hash = OpaqueTokenSupport.sha256Hex(rawRefreshToken);
      refreshTokenStore
          .findByTokenHash(hash)
          .ifPresent(token -> refreshTokenStore.revokeFamily(token.familyId(), clock.now()));
    }

    if (bearerToken != null && !bearerToken.isBlank()) {
      tokenSigner
          .verifyAccessToken(bearerToken)
          .ifPresent(
              verified -> revocationStore.revokeAccessToken(verified.jti(), verified.expiresAt()));
    }
  }
}
