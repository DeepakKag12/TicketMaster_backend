package com.showpass.infrastructure.persistence.repository;

import com.showpass.infrastructure.persistence.entity.OAuthAccountEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OAuthAccountJpaRepository extends JpaRepository<OAuthAccountEntity, UUID> {

  Optional<OAuthAccountEntity> findByProviderAndProviderUserId(
      String provider, String providerUserId);
}
