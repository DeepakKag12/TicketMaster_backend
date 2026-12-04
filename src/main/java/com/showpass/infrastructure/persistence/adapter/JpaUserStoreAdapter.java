package com.showpass.infrastructure.persistence.adapter;

import com.showpass.domain.model.Role;
import com.showpass.domain.model.UserAccount;
import com.showpass.domain.port.AuthUserStore;
import com.showpass.domain.port.Clock;
import com.showpass.infrastructure.persistence.entity.CityEntity;
import com.showpass.infrastructure.persistence.entity.UserEntity;
import com.showpass.infrastructure.persistence.repository.CityJpaRepository;
import com.showpass.infrastructure.persistence.repository.UserJpaRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** JPA adapter implementing AuthUserStore. */
@Component
public class JpaUserStoreAdapter implements AuthUserStore {

  private final UserJpaRepository userRepository;
  private final CityJpaRepository cityRepository;
  private final Clock clock;

  public JpaUserStoreAdapter(
      UserJpaRepository userRepository, CityJpaRepository cityRepository, Clock clock) {
    this.userRepository = userRepository;
    this.cityRepository = cityRepository;
    this.clock = clock;
  }

  @Override
  public boolean existsByEmail(String normalizedEmail) {
    return userRepository.existsByNormalizedEmail(normalizedEmail);
  }

  @Override
  public Optional<UserAccount> findById(UUID userId) {
    return userRepository.findByIdWithCity(userId).map(this::toDomain);
  }

  @Override
  public Optional<UserAccount> findByEmail(String normalizedEmail) {
    return userRepository.findByNormalizedEmail(normalizedEmail).map(this::toDomain);
  }

  @Override
  public UserAccount createUser(
      String fullName,
      String normalizedEmail,
      String passwordHash,
      String phone,
      Role role,
      UUID savedCityId) {
    Instant now = clock.now();
    CityEntity city =
        savedCityId == null ? null : cityRepository.findById(savedCityId).orElse(null);
    UserEntity entity =
        new UserEntity(
            UUID.randomUUID(),
            fullName,
            normalizedEmail,
            passwordHash,
            phone,
            role,
            city,
            now,
            now);
    return toDomain(userRepository.save(entity));
  }

  @Override
  public UserAccount updateProfile(UUID userId, String fullName, String phone, UUID savedCityId) {
    UserEntity entity = userRepository.findByIdWithCity(userId).orElseThrow();
    entity.setFullName(fullName);
    entity.setPhone(phone);
    entity.setSavedCity(
        savedCityId == null ? null : cityRepository.findById(savedCityId).orElse(null));
    entity.setUpdatedAt(clock.now());
    return toDomain(userRepository.save(entity));
  }

  @Override
  public void updatePasswordHash(UUID userId, String newPasswordHash) {
    UserEntity entity = userRepository.findById(userId).orElseThrow();
    entity.setPasswordHash(newPasswordHash);
    entity.setUpdatedAt(clock.now());
    userRepository.save(entity);
  }

  @Override
  public boolean cityExists(UUID cityId) {
    return cityRepository.existsById(cityId);
  }

  private UserAccount toDomain(UserEntity entity) {
    CityEntity city = entity.getSavedCity();
    return new UserAccount(
        entity.getId(),
        entity.getFullName(),
        entity.getEmail(),
        entity.getPasswordHash(),
        entity.getPhone(),
        entity.getRole(),
        city != null ? city.getId() : null,
        city != null ? city.getSlug() : null,
        city != null ? city.getName() : null,
        entity.getCreatedAt());
  }
}
