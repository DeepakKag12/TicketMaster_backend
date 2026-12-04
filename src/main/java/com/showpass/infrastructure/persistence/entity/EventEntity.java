package com.showpass.infrastructure.persistence.entity;

import com.showpass.domain.model.EventCategory;
import com.showpass.domain.model.EventStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "events")
public class EventEntity {

  @Id private UUID id;

  @Column(name = "organizer_id", nullable = false)
  private UUID organizerId;

  @Column(nullable = false, length = 200)
  private String title;

  @Column(nullable = false, unique = true, length = 220)
  private String slug;

  @Column(nullable = false, columnDefinition = "TEXT")
  private String description;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private EventCategory category;

  @Column(nullable = false, length = 80)
  private String genre;

  @Column(nullable = false, length = 64)
  private String language;

  @Column(name = "duration_mins", nullable = false)
  private int durationMins;

  @Column(name = "age_rating", length = 32)
  private String ageRating;

  @Column(name = "poster_url", nullable = false, columnDefinition = "TEXT")
  private String posterUrl;

  @Column(name = "banner_url", nullable = false, columnDefinition = "TEXT")
  private String bannerUrl;

  @JdbcTypeCode(SqlTypes.ARRAY)
  @Column(nullable = false, columnDefinition = "text[]")
  private String[] tags;

  @Column(name = "is_high_demand", nullable = false)
  private boolean highDemand;

  @Column(name = "ticket_limit_per_order", nullable = false)
  private int ticketLimitPerOrder;

  @Column(columnDefinition = "TEXT")
  private String info;

  @Column(name = "please_note", columnDefinition = "TEXT")
  private String pleaseNote;

  @Column(name = "accessibility_info", columnDefinition = "TEXT")
  private String accessibilityInfo;

  @Column(name = "popularity_score", nullable = false)
  private int popularityScore;

  @Column(name = "on_sale_at")
  private Instant onSaleAt;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private EventStatus status;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected EventEntity() {}

  public EventEntity(
      UUID id,
      UUID organizerId,
      String title,
      String slug,
      String description,
      EventCategory category,
      String genre,
      String language,
      int durationMins,
      String ageRating,
      String posterUrl,
      String bannerUrl,
      String[] tags,
      boolean highDemand,
      int ticketLimitPerOrder,
      String info,
      String pleaseNote,
      String accessibilityInfo,
      int popularityScore,
      Instant onSaleAt,
      EventStatus status,
      Instant createdAt,
      Instant updatedAt) {
    this.id = id;
    this.organizerId = organizerId;
    this.title = title;
    this.slug = slug;
    this.description = description;
    this.category = category;
    this.genre = genre;
    this.language = language;
    this.durationMins = durationMins;
    this.ageRating = ageRating;
    this.posterUrl = posterUrl;
    this.bannerUrl = bannerUrl;
    this.tags = tags;
    this.highDemand = highDemand;
    this.ticketLimitPerOrder = ticketLimitPerOrder;
    this.info = info;
    this.pleaseNote = pleaseNote;
    this.accessibilityInfo = accessibilityInfo;
    this.popularityScore = popularityScore;
    this.onSaleAt = onSaleAt;
    this.status = status;
    this.createdAt = createdAt;
    this.updatedAt = updatedAt;
  }

  public UUID getId() {
    return id;
  }

  public UUID getOrganizerId() {
    return organizerId;
  }

  public String getTitle() {
    return title;
  }

  public String getSlug() {
    return slug;
  }

  public String getDescription() {
    return description;
  }

  public EventCategory getCategory() {
    return category;
  }

  public String getGenre() {
    return genre;
  }

  public String getLanguage() {
    return language;
  }

  public int getDurationMins() {
    return durationMins;
  }

  public String getAgeRating() {
    return ageRating;
  }

  public String getPosterUrl() {
    return posterUrl;
  }

  public String getBannerUrl() {
    return bannerUrl;
  }

  public String[] getTags() {
    return tags;
  }

  public boolean isHighDemand() {
    return highDemand;
  }

  public int getTicketLimitPerOrder() {
    return ticketLimitPerOrder;
  }

  public String getInfo() {
    return info;
  }

  public String getPleaseNote() {
    return pleaseNote;
  }

  public String getAccessibilityInfo() {
    return accessibilityInfo;
  }

  public int getPopularityScore() {
    return popularityScore;
  }

  public Instant getOnSaleAt() {
    return onSaleAt;
  }

  public EventStatus getStatus() {
    return status;
  }
}
