package com.showpass.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cities")
public class CityEntity {

  @Id private UUID id;

  @Column(nullable = false, length = 100)
  private String name;

  @Column(nullable = false, unique = true, length = 100)
  private String slug;

  @Column(nullable = false, length = 100)
  private String state;

  @Column(name = "country_code", nullable = false, length = 2)
  private String countryCode = "IN";

  @Column(nullable = false)
  private double latitude;

  @Column(nullable = false)
  private double longitude;

  @Column(name = "is_popular", nullable = false)
  private boolean popular;

  @Column(name = "display_order", nullable = false)
  private int displayOrder;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected CityEntity() {}

  public CityEntity(
      UUID id,
      String name,
      String slug,
      String state,
      double latitude,
      double longitude,
      boolean popular,
      int displayOrder,
      Instant createdAt) {
    this.id = id;
    this.name = name;
    this.slug = slug;
    this.state = state;
    this.countryCode = "IN";
    this.latitude = latitude;
    this.longitude = longitude;
    this.popular = popular;
    this.displayOrder = displayOrder;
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

  public String getState() {
    return state;
  }

  public String getCountryCode() {
    return countryCode;
  }

  public double getLatitude() {
    return latitude;
  }

  public double getLongitude() {
    return longitude;
  }

  public boolean isPopular() {
    return popular;
  }

  public int getDisplayOrder() {
    return displayOrder;
  }
}
