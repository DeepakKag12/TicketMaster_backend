package com.showpass.domain.port;

/** Password hashing and verification port backed by Argon2id. */
public interface PasswordHasher {

  String hash(String rawPassword);

  boolean matches(String rawPassword, String encodedHash);
}
