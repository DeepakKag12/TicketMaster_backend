package com.showpass.application.usecase.auth;

import com.showpass.application.policy.AuthSettings;
import com.showpass.application.service.OpaqueTokenSupport;
import com.showpass.domain.exception.BusinessRuleException;
import com.showpass.domain.port.AuditLogger;
import com.showpass.domain.port.AuthTokenStore;
import com.showpass.domain.port.AuthUserStore;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.NotificationSender;
import com.showpass.domain.port.PasswordHasher;
import com.showpass.domain.port.RefreshTokenStore;
import com.showpass.domain.port.TokenRevocationStore;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles password reset requests without revealing account existence, and verifies single-use
 * reset tokens.
 */
@Service
public class PasswordResetUseCase {

  private static final Duration RESET_TTL = Duration.ofMinutes(30);

  private final AuthUserStore userStore;
  private final AuthTokenStore tokenStore;
  private final PasswordHasher passwordHasher;
  private final RefreshTokenStore refreshTokenStore;
  private final TokenRevocationStore revocationStore;
  private final NotificationSender notificationSender;
  private final AuditLogger auditLogger;
  private final AuthSettings settings;
  private final Clock clock;

  public PasswordResetUseCase(
      AuthUserStore userStore,
      AuthTokenStore tokenStore,
      PasswordHasher passwordHasher,
      RefreshTokenStore refreshTokenStore,
      TokenRevocationStore revocationStore,
      NotificationSender notificationSender,
      AuditLogger auditLogger,
      AuthSettings settings,
      Clock clock) {
    this.userStore = userStore;
    this.tokenStore = tokenStore;
    this.passwordHasher = passwordHasher;
    this.refreshTokenStore = refreshTokenStore;
    this.revocationStore = revocationStore;
    this.notificationSender = notificationSender;
    this.auditLogger = auditLogger;
    this.settings = settings;
    this.clock = clock;
  }

  @Transactional
  public void requestReset(String email, String clientIp) {
    String normalized = email.trim().toLowerCase(Locale.ROOT);
    userStore
        .findByEmail(normalized)
        .ifPresent(
            user -> {
              String rawToken = OpaqueTokenSupport.generateOpaqueToken();
              String hash = OpaqueTokenSupport.sha256Hex(rawToken);
              Instant expiresAt = clock.now().plus(RESET_TTL);
              tokenStore.savePasswordResetToken(user.id(), hash, expiresAt);

              String base = settings.frontendBaseUrl().replaceAll("/$", "");
              String resetLink = base + "/reset-password?token=" + rawToken;
              notificationSender.sendPasswordReset(user.email(), user.fullName(), resetLink);
              auditLogger.log(
                  user.id(),
                  "AUTH_PASSWORD_RESET_REQUESTED",
                  "USER",
                  user.id(),
                  Map.of(),
                  clientIp);
            });
  }

  @Transactional
  public void confirmReset(String rawToken, String newPassword, String clientIp) {
    String hash = OpaqueTokenSupport.sha256Hex(rawToken.trim());
    AuthTokenStore.ResetTokenRecord record =
        tokenStore
            .findPasswordResetToken(hash)
            .orElseThrow(() -> new BusinessRuleException("Reset token is invalid or has expired."));

    Instant now = clock.now();
    if (record.usedAt() != null || record.expiresAt().isBefore(now)) {
      throw new BusinessRuleException("Reset token is invalid or has expired.");
    }

    String encoded = passwordHasher.hash(newPassword);
    userStore.updatePasswordHash(record.userId(), encoded);
    tokenStore.markPasswordResetTokenUsed(record.id(), now);
    refreshTokenStore.revokeAllForUser(record.userId(), now);
    revocationStore.revokeAllUserTokensBefore(record.userId(), now);

    auditLogger.log(
        record.userId(),
        "AUTH_PASSWORD_RESET_COMPLETED",
        "USER",
        record.userId(),
        Map.of(),
        clientIp);
  }
}
