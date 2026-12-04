package com.showpass.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "oauth_accounts")
public class OAuthAccountEntity {

  @Id private UUID id;

  @Column(name = "user_id", nullable = false)
  private UUID userId;

  @Column(nullable = false, length = 32)
  private String provider;

  @Column(name = "provider_user_id", nullable = false, length = 255)
  private String providerUserId;

  @Column(length = 255)
  private String email;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected OAuthAccountEntity() {}

  public OAuthAccountEntity(
      UUID id,
      UUID userId,
      String provider,
      String providerUserId,
      String email,
      Instant createdAt) {
    this.id = id;
    this.userId = userId;
    this.provider = provider;
    this.providerUserId = providerUserId;
    this.email = email;
    this.createdAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getUserId() {
    return userId;
  }
}
