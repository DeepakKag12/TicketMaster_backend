package com.showpass.application.usecase.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.showpass.application.dto.auth.AuthSessionResult;
import com.showpass.application.dto.auth.LoginUserCommand;
import com.showpass.application.dto.auth.RegisterUserCommand;
import com.showpass.application.policy.AuthSettings;
import com.showpass.application.service.AuthSessionIssuer;
import com.showpass.application.service.OpaqueTokenSupport;
import com.showpass.domain.exception.ConflictException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.exception.UnauthorizedException;
import com.showpass.domain.model.AuthMethod;
import com.showpass.domain.model.Role;
import com.showpass.domain.model.UserAccount;
import com.showpass.domain.port.AuditLogger;
import com.showpass.domain.port.AuthStrategy;
import com.showpass.domain.port.AuthTokenStore;
import com.showpass.domain.port.AuthUserStore;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.NotificationSender;
import com.showpass.domain.port.PasswordHasher;
import com.showpass.domain.port.RateLimiter;
import com.showpass.domain.port.RefreshTokenStore;
import com.showpass.domain.port.TokenRevocationStore;
import com.showpass.domain.port.TokenSigner;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuthUseCasesTest {

  private static final Instant NOW = Instant.parse("2026-12-04T08:00:00Z");

  private AuthUserStore userStore;
  private PasswordHasher passwordHasher;
  private TokenSigner tokenSigner;
  private RefreshTokenStore refreshTokenStore;
  private AuthTokenStore authTokenStore;
  private TokenRevocationStore revocationStore;
  private RateLimiter rateLimiter;
  private NotificationSender notificationSender;
  private AuditLogger auditLogger;
  private Clock clock;
  private AuthSessionIssuer sessionIssuer;

  @BeforeEach
  void setUp() {
    userStore = mock(AuthUserStore.class);
    passwordHasher = mock(PasswordHasher.class);
    tokenSigner = mock(TokenSigner.class);
    refreshTokenStore = mock(RefreshTokenStore.class);
    authTokenStore = mock(AuthTokenStore.class);
    revocationStore = mock(TokenRevocationStore.class);
    rateLimiter = mock(RateLimiter.class);
    notificationSender = mock(NotificationSender.class);
    auditLogger = mock(AuditLogger.class);
    clock = () -> NOW;

    AuthSettings settings =
        new AuthSettings(604800000L, 43200000L, "http://localhost:5173", 60, 120);
    sessionIssuer = new AuthSessionIssuer(tokenSigner, refreshTokenStore, settings, clock);
  }

  @Test
  void registerRejectsDuplicateEmailAndHashesPassword() {
    RegisterUserUseCase useCase =
        new RegisterUserUseCase(userStore, passwordHasher, sessionIssuer, auditLogger);

    when(userStore.existsByEmail("fan@showpass.dev")).thenReturn(true);

    assertThatThrownBy(
            () ->
                useCase.execute(
                    new RegisterUserCommand(
                        "Fan User", "FAN@showpass.dev", "StrongPass@1", null, null, "127.0.0.1")))
        .isInstanceOf(ConflictException.class);

    when(userStore.existsByEmail("new@showpass.dev")).thenReturn(false);
    when(passwordHasher.hash("StrongPass@1")).thenReturn("argon2_hash");
    UserAccount created =
        new UserAccount(
            UUID.randomUUID(),
            "New Fan",
            "new@showpass.dev",
            "argon2_hash",
            null,
            Role.USER,
            null,
            null,
            null,
            NOW);
    when(userStore.createUser("New Fan", "new@showpass.dev", "argon2_hash", null, Role.USER, null))
        .thenReturn(created);
    when(tokenSigner.issueAccessToken(any()))
        .thenReturn(new TokenSigner.SignedToken("jwt-token", "jti-1", NOW.plusSeconds(900), 900));

    AuthSessionResult result =
        useCase.execute(
            new RegisterUserCommand(
                "New Fan", "new@showpass.dev", "StrongPass@1", null, null, "127.0.0.1"));

    assertThat(result.accessToken()).isEqualTo("jwt-token");
    assertThat(result.user().role()).isEqualTo(Role.USER);
    verify(refreshTokenStore).save(eq(created.id()), anyString(), any(), any(), eq(NOW));
  }

  @Test
  void refreshDetectsReuseAndRevokesEntireFamily() {
    RefreshTokenUseCase useCase =
        new RefreshTokenUseCase(refreshTokenStore, userStore, sessionIssuer, auditLogger, clock);

    UUID familyId = UUID.randomUUID();
    UUID userId = UUID.randomUUID();
    String rawToken = "reused-raw-token";
    String hash = OpaqueTokenSupport.sha256Hex(rawToken);
    when(refreshTokenStore.findByTokenHash(hash))
        .thenReturn(
            Optional.of(
                new RefreshTokenStore.StoredRefreshToken(
                    UUID.randomUUID(),
                    userId,
                    hash,
                    familyId,
                    NOW.plusSeconds(3600),
                    NOW.minusSeconds(10),
                    null)));

    assertThatThrownBy(() -> useCase.execute(rawToken, "127.0.0.1"))
        .isInstanceOf(UnauthorizedException.class)
        .satisfies(
            ex ->
                assertThat(((UnauthorizedException) ex).errorCode())
                    .isEqualTo(ErrorCode.TOKEN_REUSE_DETECTED));

    verify(refreshTokenStore).revokeFamily(familyId, NOW);
    verify(auditLogger)
        .log(
            eq(userId),
            eq("AUTH_REFRESH_REUSE_DETECTED"),
            eq("REFRESH_FAMILY"),
            eq(familyId),
            any(),
            any());
  }

  @Test
  void forgotPasswordDoesNotNotifyForUnknownEmail() {
    AuthSettings settings =
        new AuthSettings(604800000L, 43200000L, "http://localhost:5173", 60, 120);
    PasswordResetUseCase useCase =
        new PasswordResetUseCase(
            userStore,
            authTokenStore,
            passwordHasher,
            refreshTokenStore,
            revocationStore,
            notificationSender,
            auditLogger,
            settings,
            clock);

    when(userStore.findByEmail("missing@showpass.dev")).thenReturn(Optional.empty());
    useCase.requestReset("missing@showpass.dev", "127.0.0.1");

    verify(notificationSender, never()).sendPasswordReset(anyString(), anyString(), anyString());
    verify(authTokenStore, never()).savePasswordResetToken(any(), anyString(), any());
  }

  @Test
  void loginDelegatesToMatchingStrategyAndResetsLockoutOnSuccess() {
    AuthStrategy passwordStrategy = mock(AuthStrategy.class);
    when(passwordStrategy.method()).thenReturn(AuthMethod.PASSWORD);
    UserAccount user =
        new UserAccount(
            UUID.randomUUID(),
            "Fan",
            "fan@showpass.dev",
            "hash",
            null,
            Role.USER,
            null,
            null,
            null,
            NOW);
    when(passwordStrategy.authenticate(any())).thenReturn(user);
    when(rateLimiter.checkAndConsume(anyString(), anyInt(), any(Duration.class)))
        .thenReturn(new RateLimiter.RateLimitResult(true, 10, 0));
    when(tokenSigner.issueAccessToken(any()))
        .thenReturn(new TokenSigner.SignedToken("jwt-ok", "jti-2", NOW.plusSeconds(900), 900));

    AuthSettings settings =
        new AuthSettings(604800000L, 43200000L, "http://localhost:5173", 60, 120);
    LoginUseCase useCase =
        new LoginUseCase(
            List.of(passwordStrategy), rateLimiter, sessionIssuer, auditLogger, settings);

    AuthSessionResult res =
        useCase.execute(
            new LoginUserCommand(
                AuthMethod.PASSWORD, "fan@showpass.dev", "pw", null, null, true, "127.0.0.1"));

    assertThat(res.accessToken()).isEqualTo("jwt-ok");
    verify(rateLimiter).reset("auth:lockout:" + OpaqueTokenSupport.sha256Hex("fan@showpass.dev"));
  }
}
