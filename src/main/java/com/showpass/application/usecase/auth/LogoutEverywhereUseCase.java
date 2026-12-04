package com.showpass.application.usecase.auth;

import com.showpass.domain.port.AuditLogger;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.RefreshTokenStore;
import com.showpass.domain.port.TokenRevocationStore;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Revokes every active refresh token family and invalidates all outstanding JWTs for the user. */
@Service
public class LogoutEverywhereUseCase {

  private final Authorizer authorizer;
  private final RefreshTokenStore refreshTokenStore;
  private final TokenRevocationStore revocationStore;
  private final AuditLogger auditLogger;
  private final Clock clock;

  public LogoutEverywhereUseCase(
      Authorizer authorizer,
      RefreshTokenStore refreshTokenStore,
      TokenRevocationStore revocationStore,
      AuditLogger auditLogger,
      Clock clock) {
    this.authorizer = authorizer;
    this.refreshTokenStore = refreshTokenStore;
    this.revocationStore = revocationStore;
    this.auditLogger = auditLogger;
    this.clock = clock;
  }

  @Transactional
  public void execute(String clientIp) {
    UUID userId = authorizer.requireCurrentUserId();
    Instant now = clock.now();
    refreshTokenStore.revokeAllForUser(userId, now);
    revocationStore.revokeAllUserTokensBefore(userId, now);
    auditLogger.log(userId, "AUTH_LOGOUT_ALL", "USER", userId, Map.of(), clientIp);
  }
}
