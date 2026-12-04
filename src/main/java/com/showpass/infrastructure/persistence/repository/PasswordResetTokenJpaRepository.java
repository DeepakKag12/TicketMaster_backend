package com.showpass.infrastructure.persistence.repository;

import com.showpass.infrastructure.persistence.entity.PasswordResetTokenEntity;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PasswordResetTokenJpaRepository
    extends JpaRepository<PasswordResetTokenEntity, UUID> {

  Optional<PasswordResetTokenEntity> findByTokenHash(String tokenHash);

  @Modifying
  @Query(
      "UPDATE PasswordResetTokenEntity p SET p.usedAt = :usedAt WHERE p.id = :id AND p.usedAt IS"
          + " NULL")
  int markUsed(@Param("id") UUID id, @Param("usedAt") Instant usedAt);
}
