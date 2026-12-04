package com.showpass.domain.port;

import com.showpass.domain.model.Role;
import com.showpass.domain.model.UserAccount;
import java.util.Optional;
import java.util.UUID;

/** Persistence port for user account creation, lookup, and profile updates. */
public interface AuthUserStore {

  boolean existsByEmail(String normalizedEmail);

  Optional<UserAccount> findById(UUID userId);

  Optional<UserAccount> findByEmail(String normalizedEmail);

  UserAccount createUser(
      String fullName,
      String normalizedEmail,
      String passwordHash,
      String phone,
      Role role,
      UUID savedCityId);

  UserAccount updateProfile(UUID userId, String fullName, String phone, UUID savedCityId);

  void updatePasswordHash(UUID userId, String newPasswordHash);

  boolean cityExists(UUID cityId);
}
