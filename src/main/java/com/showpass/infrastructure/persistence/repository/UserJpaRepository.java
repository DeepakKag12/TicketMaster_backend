package com.showpass.infrastructure.persistence.repository;

import com.showpass.infrastructure.persistence.entity.UserEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserJpaRepository extends JpaRepository<UserEntity, UUID> {

  @Query("SELECT COUNT(u) > 0 FROM UserEntity u WHERE LOWER(u.email) = LOWER(:email)")
  boolean existsByNormalizedEmail(@Param("email") String email);

  @Query(
      "SELECT u FROM UserEntity u LEFT JOIN FETCH u.savedCity WHERE LOWER(u.email) = LOWER(:email)")
  Optional<UserEntity> findByNormalizedEmail(@Param("email") String email);

  @Query("SELECT u FROM UserEntity u LEFT JOIN FETCH u.savedCity WHERE u.id = :id")
  Optional<UserEntity> findByIdWithCity(@Param("id") UUID id);
}
