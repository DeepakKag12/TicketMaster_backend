package com.showpass.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "attractions")
public class AttractionEntity {

  @Id private UUID id;

  @Column(nullable = false, length = 160)
  private String name;

  @Column(nullable = false, unique = true, length = 180)
  private String slug;

  @Column(nullable = false, columnDefinition = "TEXT")
  private String bio;

  @Column(name = "primary_genre", nullable = false, length = 80)
  private String primaryGenre;

  @Column(name = "image_url", nullable = false, columnDefinition = "TEXT")
  private String imageUrl;

  @Column(name = "banner_url", nullable = false, columnDefinition = "TEXT")
  private String bannerUrl;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "social_links", nullable = false, columnDefinition = "jsonb")
  private Map<String, String> socialLinks;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected AttractionEntity() {}

  public AttractionEntity(
      UUID id,
      String name,
      String slug,
      String bio,
      String primaryGenre,
      String imageUrl,
      String bannerUrl,
      Map<String, String> socialLinks,
      Instant createdAt) {
    this.id = id;
    this.name = name;
    this.slug = slug;
    this.bio = bio;
    this.primaryGenre = primaryGenre;
    this.imageUrl = imageUrl;
    this.bannerUrl = bannerUrl;
    this.socialLinks = socialLinks;
    this.createdAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public String getSlug() {
    return slug;
  }

  public String getBio() {
    return bio;
  }

  public String getPrimaryGenre() {
    return primaryGenre;
  }

  public String getImageUrl() {
    return imageUrl;
  }

  public String getBannerUrl() {
    return bannerUrl;
  }

  public Map<String, String> getSocialLinks() {
    return socialLinks;
  }
}
