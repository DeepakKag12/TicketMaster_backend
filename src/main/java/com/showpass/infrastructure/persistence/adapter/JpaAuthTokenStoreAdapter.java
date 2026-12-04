package com.showpass.infrastructure.persistence.adapter;

import com.showpass.domain.port.AuthTokenStore;
import com.showpass.domain.port.Clock;
import com.showpass.infrastructure.persistence.entity.OAuthAccountEntity;
import com.showpass.infrastructure.persistence.entity.PasswordResetTokenEntity;
import com.showpass.infrastructure.persistence.repository.OAuthAccountJpaRepository;
import com.showpass.infrastructure.persistence.repository.PasswordResetTokenJpaRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** JPA adapter for password reset tokens and linked OAuth accounts. */
@Component
public class JpaAuthTokenStoreAdapter implements AuthTokenStore {

  private final PasswordResetTokenJpaRepository resetRepository;
  private final OAuthAccountJpaRepository oauthRepository;
  private final Clock clock;

  public JpaAuthTokenStoreAdapter(
      PasswordResetTokenJpaRepository resetRepository,
      OAuthAccountJpaRepository oauthRepository,
      Clock clock) {
    this.resetRepository = resetRepository;
    this.oauthRepository = oauthRepository;
    this.clock = clock;
  }

  @Override
  public void savePasswordResetToken(UUID userId, String tokenHash, Instant expiresAt) {
    resetRepository.save(
        new PasswordResetTokenEntity(UUID.randomUUID(), userId, tokenHash, expiresAt, clock.now()));
  }

  @Override
  public Optional<ResetTokenRecord> findPasswordResetToken(String tokenHash) {
    return resetRepository
        .findByTokenHash(tokenHash)
        .map(
            e ->
                new ResetTokenRecord(
                    e.getId(), e.getUserId(), e.getTokenHash(), e.getExpiresAt(), e.getUsedAt()));
  }

  @Override
  public void markPasswordResetTokenUsed(UUID tokenId, Instant usedAt) {
    resetRepository.markUsed(tokenId, usedAt);
  }

  @Override
  public Optional<UUID> findUserIdByOAuth(String provider, String providerUserId) {
    return oauthRepository
        .findByProviderAndProviderUserId(provider, providerUserId)
        .map(OAuthAccountEntity::getUserId);
  }

  @Override
  public void linkOAuthAccount(UUID userId, String provider, String providerUserId, String email) {
    oauthRepository.save(
        new OAuthAccountEntity(
            UUID.randomUUID(), userId, provider, providerUserId, email, clock.now()));
  }
}
