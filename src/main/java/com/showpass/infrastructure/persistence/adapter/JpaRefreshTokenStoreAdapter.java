package com.showpass.infrastructure.persistence.adapter;

import com.showpass.domain.port.RefreshTokenStore;
import com.showpass.infrastructure.persistence.entity.RefreshTokenEntity;
import com.showpass.infrastructure.persistence.repository.RefreshTokenJpaRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** JPA adapter implementing RefreshTokenStore. */
@Component
public class JpaRefreshTokenStoreAdapter implements RefreshTokenStore {

  private final RefreshTokenJpaRepository repository;

  public JpaRefreshTokenStoreAdapter(RefreshTokenJpaRepository repository) {
    this.repository = repository;
  }

  @Override
  public StoredRefreshToken save(
      UUID userId, String tokenHash, UUID familyId, Instant expiresAt, Instant createdAt) {
    RefreshTokenEntity entity =
        new RefreshTokenEntity(
            UUID.randomUUID(), userId, tokenHash, familyId, expiresAt, createdAt);
    return toRecord(repository.save(entity));
  }

  @Override
  public Optional<StoredRefreshToken> findByTokenHash(String tokenHash) {
    return repository.findByTokenHash(tokenHash).map(this::toRecord);
  }

  @Override
  public void markRotated(UUID tokenId, Instant rotatedAt) {
    repository.markRotated(tokenId, rotatedAt);
  }

  @Override
  public void revokeFamily(UUID familyId, Instant revokedAt) {
    repository.revokeFamily(familyId, revokedAt);
  }

  @Override
  public void revokeAllForUser(UUID userId, Instant revokedAt) {
    repository.revokeAllForUser(userId, revokedAt);
  }

  private StoredRefreshToken toRecord(RefreshTokenEntity entity) {
    return new StoredRefreshToken(
        entity.getId(),
        entity.getUserId(),
        entity.getTokenHash(),
        entity.getFamilyId(),
        entity.getExpiresAt(),
        entity.getRotatedAt(),
        entity.getRevokedAt());
  }
}
