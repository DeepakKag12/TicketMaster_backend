package com.showpass.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "venues")
public class VenueEntity {

  @Id private UUID id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "city_id", nullable = false)
  private CityEntity city;

  @Column(nullable = false, length = 160)
  private String name;

  @Column(nullable = false, unique = true, length = 180)
  private String slug;

  @Column(nullable = false, columnDefinition = "TEXT")
  private String address;

  @Column(nullable = false)
  private double latitude;

  @Column(nullable = false)
  private double longitude;

  @Column(nullable = false, length = 64)
  private String timezone;

  @Column(name = "parking_info", columnDefinition = "TEXT")
  private String parkingInfo;

  @Column(name = "accessibility_info", columnDefinition = "TEXT")
  private String accessibilityInfo;

  @Column(name = "total_capacity", nullable = false)
  private int totalCapacity;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "layout_metadata", nullable = false, columnDefinition = "jsonb")
  private Map<String, Object> layoutMetadata;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected VenueEntity() {}

  public VenueEntity(
      UUID id,
      CityEntity city,
      String name,
      String slug,
      String address,
      double latitude,
      double longitude,
      String timezone,
      String parkingInfo,
      String accessibilityInfo,
      int totalCapacity,
      Map<String, Object> layoutMetadata,
      Instant createdAt) {
    this.id = id;
    this.city = city;
    this.name = name;
    this.slug = slug;
    this.address = address;
    this.latitude = latitude;
    this.longitude = longitude;
    this.timezone = timezone;
    this.parkingInfo = parkingInfo;
    this.accessibilityInfo = accessibilityInfo;
    this.totalCapacity = totalCapacity;
    this.layoutMetadata = layoutMetadata;
    this.createdAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public CityEntity getCity() {
    return city;
  }

  public String getName() {
    return name;
  }

  public String getSlug() {
    return slug;
  }

  public String getAddress() {
    return address;
  }

  public double getLatitude() {
    return latitude;
  }

  public double getLongitude() {
    return longitude;
  }

  public String getTimezone() {
    return timezone;
  }

  public String getParkingInfo() {
    return parkingInfo;
  }

  public String getAccessibilityInfo() {
    return accessibilityInfo;
  }

  public int getTotalCapacity() {
    return totalCapacity;
  }

  public Map<String, Object> getLayoutMetadata() {
    return layoutMetadata;
  }
}
