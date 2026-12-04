package com.showpass.infrastructure.security;

import static com.showpass.infrastructure.config.EnvironmentStartupValidator.containsPlaceholder;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.exception.UnauthorizedException;
import com.showpass.domain.model.AuthMethod;
import com.showpass.domain.model.Role;
import com.showpass.domain.model.UserAccount;
import com.showpass.domain.port.AuthStrategy;
import com.showpass.domain.port.AuthTokenStore;
import com.showpass.domain.port.AuthUserStore;
import com.showpass.infrastructure.config.ShowPassProperties;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

/**
 * Google OAuth authentication strategy verifying Google ID tokens against Google's JWKS when
 * configured, or returning a clear 503 status when placeholder credentials are active.
 */
@Component
public class GoogleOAuthStrategy implements AuthStrategy {

  private static final String GOOGLE_JWKS_URI = "https://www.googleapis.com/oauth2/v3/certs";

  private final ShowPassProperties properties;
  private final AuthUserStore userStore;
  private final AuthTokenStore tokenStore;

  public GoogleOAuthStrategy(
      ShowPassProperties properties, AuthUserStore userStore, AuthTokenStore tokenStore) {
    this.properties = properties;
    this.userStore = userStore;
    this.tokenStore = tokenStore;
  }

  @Override
  public AuthMethod method() {
    return AuthMethod.GOOGLE;
  }

  @Override
  public UserAccount authenticate(AuthCredential credential) {
    if (!(credential instanceof GoogleCredential googleCred)) {
      throw new IllegalArgumentException("Expected GoogleCredential");
    }

    String clientId = properties.security().googleClientId();
    String clientSecret = properties.security().googleClientSecret();
    if (isDisabled(clientId) || isDisabled(clientSecret)) {
      throw new DomainException(
          ErrorCode.SERVICE_UNAVAILABLE,
          "Google OAuth is disabled until GOOGLE_CLIENT_ID and GOOGLE_CLIENT_SECRET are"
              + " configured.");
    }

    if (googleCred.idToken() == null || googleCred.idToken().isBlank()) {
      throw new UnauthorizedException("A Google ID token is required.");
    }

    JwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(GOOGLE_JWKS_URI).build();
    Jwt jwt;
    try {
      jwt = decoder.decode(googleCred.idToken());
    } catch (Exception ex) {
      throw new UnauthorizedException("Invalid Google ID token.");
    }

    List<String> audiences = jwt.getAudience();
    if (audiences == null || !audiences.contains(clientId)) {
      throw new UnauthorizedException("Google token audience mismatch.");
    }

    String sub = jwt.getSubject();
    String email = jwt.getClaimAsString("email");
    Boolean emailVerified = jwt.getClaimAsBoolean("email_verified");
    if (email == null || !Boolean.TRUE.equals(emailVerified)) {
      throw new UnauthorizedException("Google account email must be verified.");
    }
    String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
    String name = jwt.getClaimAsString("name");
    String displayName = (name == null || name.isBlank()) ? normalizedEmail : name.trim();

    UUID linkedUserId = tokenStore.findUserIdByOAuth("GOOGLE", sub).orElse(null);
    if (linkedUserId != null) {
      return userStore
          .findById(linkedUserId)
          .orElseThrow(() -> new UnauthorizedException("Linked user account not found."));
    }

    UserAccount user =
        userStore
            .findByEmail(normalizedEmail)
            .orElseGet(
                () ->
                    userStore.createUser(
                        displayName, normalizedEmail, null, null, Role.USER, null));
    tokenStore.linkOAuthAccount(user.id(), "GOOGLE", sub, normalizedEmail);
    return user;
  }

  private boolean isDisabled(String value) {
    return value == null || value.isBlank() || containsPlaceholder(value);
  }
}
