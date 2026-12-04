package com.showpass.infrastructure.persistence.repository;

import com.showpass.infrastructure.persistence.entity.RefreshTokenEntity;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefreshTokenJpaRepository extends JpaRepository<RefreshTokenEntity, UUID> {

  Optional<RefreshTokenEntity> findByTokenHash(String tokenHash);

  @Modifying
  @Query(
      "UPDATE RefreshTokenEntity r SET r.rotatedAt = :rotatedAt WHERE r.id = :id AND r.rotatedAt IS"
          + " NULL AND r.revokedAt IS NULL")
  int markRotated(@Param("id") UUID id, @Param("rotatedAt") Instant rotatedAt);

  @Modifying
  @Query(
      "UPDATE RefreshTokenEntity r SET r.revokedAt = :revokedAt WHERE r.familyId = :familyId AND"
          + " r.revokedAt IS NULL")
  int revokeFamily(@Param("familyId") UUID familyId, @Param("revokedAt") Instant revokedAt);

  @Modifying
  @Query(
      "UPDATE RefreshTokenEntity r SET r.revokedAt = :revokedAt WHERE r.userId = :userId AND"
          + " r.revokedAt IS NULL")
  int revokeAllForUser(@Param("userId") UUID userId, @Param("revokedAt") Instant revokedAt);
}
