package com.showpass.application.usecase.auth;

import com.showpass.application.dto.auth.AuthSessionResult;
import com.showpass.application.service.AuthSessionIssuer;
import com.showpass.application.service.OpaqueTokenSupport;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.exception.UnauthorizedException;
import com.showpass.domain.model.UserAccount;
import com.showpass.domain.port.AuditLogger;
import com.showpass.domain.port.AuthUserStore;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.RefreshTokenStore;
import java.time.Instant;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Rotates refresh tokens within a token family and revokes the entire family if token reuse is
 * detected.
 */
@Service
public class RefreshTokenUseCase {

  private final RefreshTokenStore refreshTokenStore;
  private final AuthUserStore userStore;
  private final AuthSessionIssuer sessionIssuer;
  private final AuditLogger auditLogger;
  private final Clock clock;

  public RefreshTokenUseCase(
      RefreshTokenStore refreshTokenStore,
      AuthUserStore userStore,
      AuthSessionIssuer sessionIssuer,
      AuditLogger auditLogger,
      Clock clock) {
    this.refreshTokenStore = refreshTokenStore;
    this.userStore = userStore;
    this.sessionIssuer = sessionIssuer;
    this.auditLogger = auditLogger;
    this.clock = clock;
  }

  @Transactional(noRollbackFor = UnauthorizedException.class)
  public AuthSessionResult execute(String rawRefreshToken, String clientIp) {
    if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
      throw new UnauthorizedException("Refresh token cookie is missing.");
    }

    String hash = OpaqueTokenSupport.sha256Hex(rawRefreshToken);
    RefreshTokenStore.StoredRefreshToken stored =
        refreshTokenStore
            .findByTokenHash(hash)
            .orElseThrow(() -> new UnauthorizedException("Invalid refresh session."));

    Instant now = clock.now();
    if (stored.isRevokedOrRotated()) {
      refreshTokenStore.revokeFamily(stored.familyId(), now);
      auditLogger.log(
          stored.userId(),
          "AUTH_REFRESH_REUSE_DETECTED",
          "REFRESH_FAMILY",
          stored.familyId(),
          Map.of("tokenId", stored.id().toString()),
          clientIp);
      throw new UnauthorizedException(
          ErrorCode.TOKEN_REUSE_DETECTED,
          "Refresh token reuse detected. All sessions in this family were revoked.");
    }

    if (stored.expiresAt().isBefore(now)) {
      refreshTokenStore.revokeFamily(stored.familyId(), now);
      throw new UnauthorizedException(
          ErrorCode.TOKEN_EXPIRED, "Session expired. Please sign in again.");
    }

    refreshTokenStore.markRotated(stored.id(), now);
    UserAccount user =
        userStore
            .findById(stored.userId())
            .orElseThrow(() -> new UnauthorizedException("User account no longer active."));

    return sessionIssuer.issueRotatedSession(user, stored.familyId(), true);
  }
}
