package com.showpass.infrastructure.security;

import com.showpass.domain.port.PasswordHasher;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.stereotype.Component;

/** Argon2id password hasher backed by BouncyCastle via Spring Security. */
@Component
public class Argon2PasswordHasher implements PasswordHasher {

  private final Argon2PasswordEncoder encoder = new Argon2PasswordEncoder(16, 32, 1, 19456, 2);

  @Override
  public String hash(String rawPassword) {
    return encoder.encode(rawPassword);
  }

  @Override
  public boolean matches(String rawPassword, String encodedHash) {
    if (rawPassword == null || encodedHash == null || encodedHash.isBlank()) {
      return false;
    }
    return encoder.matches(rawPassword, encodedHash);
  }
}
