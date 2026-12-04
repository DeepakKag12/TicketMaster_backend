package com.showpass.infrastructure.security;

import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.exception.UnauthorizedException;
import com.showpass.domain.model.AuthMethod;
import com.showpass.domain.model.UserAccount;
import com.showpass.domain.port.AuthStrategy;
import com.showpass.domain.port.AuthUserStore;
import com.showpass.domain.port.PasswordHasher;
import org.springframework.stereotype.Component;

/**
 * Email/password authentication strategy with constant-time dummy verification on unknown users.
 */
@Component
public class PasswordAuthStrategy implements AuthStrategy {

  private final AuthUserStore userStore;
  private final PasswordHasher passwordHasher;
  private final String dummyHash;

  public PasswordAuthStrategy(AuthUserStore userStore, PasswordHasher passwordHasher) {
    this.userStore = userStore;
    this.passwordHasher = passwordHasher;
    this.dummyHash = passwordHasher.hash("ShowPassDummyConstantTimeTimingGuard!");
  }

  @Override
  public AuthMethod method() {
    return AuthMethod.PASSWORD;
  }

  @Override
  public UserAccount authenticate(AuthCredential credential) {
    if (!(credential
        instanceof PasswordCredential(String email, String password, String ignored))) {
      throw new IllegalArgumentException("Expected PasswordCredential");
    }

    UserAccount account = userStore.findByEmail(email).orElse(null);
    if (account == null || account.passwordHash() == null) {
      passwordHasher.matches(password, dummyHash);
      throw new UnauthorizedException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password.");
    }

    if (!passwordHasher.matches(password, account.passwordHash())) {
      throw new UnauthorizedException(ErrorCode.INVALID_CREDENTIALS, "Invalid email or password.");
    }

    return account;
  }
}
