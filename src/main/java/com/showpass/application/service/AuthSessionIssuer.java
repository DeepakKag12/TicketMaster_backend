package com.showpass.application.service;

import com.showpass.application.dto.auth.AuthSessionResult;
import com.showpass.application.policy.AuthSettings;
import com.showpass.domain.model.AuthenticatedPrincipal;
import com.showpass.domain.model.UserAccount;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.RefreshTokenStore;
import com.showpass.domain.port.TokenSigner;
import java.time.Instant;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** Shared session emitter minting JWT access tokens and family-tracked opaque refresh tokens. */
@Service
public class AuthSessionIssuer {

  private final TokenSigner tokenSigner;
  private final RefreshTokenStore refreshTokenStore;
  private final AuthSettings settings;
  private final Clock clock;

  public AuthSessionIssuer(
      TokenSigner tokenSigner,
      RefreshTokenStore refreshTokenStore,
      AuthSettings settings,
      Clock clock) {
    this.tokenSigner = tokenSigner;
    this.refreshTokenStore = refreshTokenStore;
    this.settings = settings;
    this.clock = clock;
  }

  public AuthSessionResult issueNewSession(UserAccount user, boolean keepMeSignedIn) {
    return issueInFamily(user, UUID.randomUUID(), keepMeSignedIn);
  }

  public AuthSessionResult issueRotatedSession(
      UserAccount user, UUID familyId, boolean keepMeSignedIn) {
    return issueInFamily(user, familyId, keepMeSignedIn);
  }

  private AuthSessionResult issueInFamily(UserAccount user, UUID familyId, boolean keepMeSignedIn) {
    AuthenticatedPrincipal principal =
        new AuthenticatedPrincipal(user.id(), user.email(), user.role());
    TokenSigner.SignedToken access = tokenSigner.issueAccessToken(principal);

    long refreshMs =
        keepMeSignedIn ? settings.refreshExpiryMs() : settings.sessionRefreshExpiryMs();
    Instant now = clock.now();
    Instant expiresAt = now.plusMillis(refreshMs);

    String rawRefresh = OpaqueTokenSupport.generateOpaqueToken();
    String refreshHash = OpaqueTokenSupport.sha256Hex(rawRefresh);
    refreshTokenStore.save(user.id(), refreshHash, familyId, expiresAt, now);

    return new AuthSessionResult(
        access.token(),
        access.expiresInSeconds(),
        rawRefresh,
        refreshMs / 1000L,
        keepMeSignedIn,
        user);
  }
}
