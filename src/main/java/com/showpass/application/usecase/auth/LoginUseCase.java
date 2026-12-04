package com.showpass.application.usecase.auth;

import com.showpass.application.dto.auth.AuthSessionResult;
import com.showpass.application.dto.auth.LoginUserCommand;
import com.showpass.application.policy.AuthSettings;
import com.showpass.application.service.AuthSessionIssuer;
import com.showpass.application.service.OpaqueTokenSupport;
import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.exception.RateLimitExceededException;
import com.showpass.domain.model.AuthMethod;
import com.showpass.domain.model.UserAccount;
import com.showpass.domain.port.AuditLogger;
import com.showpass.domain.port.AuthStrategy;
import com.showpass.domain.port.AuthStrategy.AuthCredential;
import com.showpass.domain.port.AuthStrategy.GoogleCredential;
import com.showpass.domain.port.AuthStrategy.PasswordCredential;
import com.showpass.domain.port.RateLimiter;
import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Authenticates a caller via configured AuthStrategy with distributed rate limiting. */
@Service
public class LoginUseCase {

  private static final int MAX_FAILED_LOCKOUT_ATTEMPTS = 5;
  private static final Duration LOCKOUT_WINDOW = Duration.ofMinutes(15);

  private final Map<AuthMethod, AuthStrategy> strategies;
  private final RateLimiter rateLimiter;
  private final AuthSessionIssuer sessionIssuer;
  private final AuditLogger auditLogger;
  private final AuthSettings settings;

  public LoginUseCase(
      List<AuthStrategy> strategyList,
      RateLimiter rateLimiter,
      AuthSessionIssuer sessionIssuer,
      AuditLogger auditLogger,
      AuthSettings settings) {
    EnumMap<AuthMethod, AuthStrategy> map = new EnumMap<>(AuthMethod.class);
    for (AuthStrategy strategy : strategyList) {
      map.put(strategy.method(), strategy);
    }
    this.strategies = Map.copyOf(map);
    this.rateLimiter = rateLimiter;
    this.sessionIssuer = sessionIssuer;
    this.auditLogger = auditLogger;
    this.settings = settings;
  }

  @Transactional(noRollbackFor = DomainException.class)
  public AuthSessionResult execute(LoginUserCommand command) {
    String ipKey = "auth:rl:ip:" + safeIp(command.clientIp());
    RateLimiter.RateLimitResult ipDecision =
        rateLimiter.checkAndConsume(
            ipKey,
            settings.loginRateLimitMaxAttempts(),
            Duration.ofSeconds(settings.loginRateLimitWindowSeconds()));
    if (!ipDecision.allowed()) {
      throw new RateLimitExceededException(
          "Too many login requests. Please try again shortly.", ipDecision.retryAfterSeconds());
    }

    String lockoutBucket = lockoutKey(command);
    if (lockoutBucket != null) {
      RateLimiter.RateLimitResult accountDecision =
          rateLimiter.checkAndConsume(lockoutBucket, MAX_FAILED_LOCKOUT_ATTEMPTS, LOCKOUT_WINDOW);
      if (!accountDecision.allowed()) {
        throw new RateLimitExceededException(
            "Too many failed sign-in attempts. Please wait before trying again.",
            accountDecision.retryAfterSeconds());
      }
    }

    AuthStrategy strategy = strategies.get(command.method());
    if (strategy == null) {
      throw new DomainException(
          ErrorCode.VALIDATION_ERROR, "Unsupported authentication method: " + command.method());
    }

    AuthCredential credential =
        switch (command.method()) {
          case PASSWORD ->
              new PasswordCredential(
                  command.email() == null ? "" : command.email().trim().toLowerCase(Locale.ROOT),
                  command.password() == null ? "" : command.password(),
                  safeIp(command.clientIp()));
          case GOOGLE ->
              new GoogleCredential(
                  command.idToken(), command.authorizationCode(), safeIp(command.clientIp()));
        };

    UserAccount authenticated = strategy.authenticate(credential);
    if (lockoutBucket != null) {
      rateLimiter.reset(lockoutBucket);
    }

    auditLogger.log(
        authenticated.id(),
        "AUTH_LOGIN",
        "USER",
        authenticated.id(),
        Map.of("method", command.method().name()),
        command.clientIp());

    return sessionIssuer.issueNewSession(authenticated, command.keepMeSignedIn());
  }

  private String lockoutKey(LoginUserCommand command) {
    if (command.method() != AuthMethod.PASSWORD || command.email() == null) {
      return null;
    }
    String normalized = command.email().trim().toLowerCase(Locale.ROOT);
    return "auth:lockout:" + OpaqueTokenSupport.sha256Hex(normalized);
  }

  private String safeIp(String ip) {
    return (ip == null || ip.isBlank()) ? "unknown" : ip;
  }
}
