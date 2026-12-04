package com.showpass.infrastructure.persistence.entity;

import com.showpass.domain.model.SeatTierType;
import com.showpass.domain.model.SectionKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "venue_sections")
public class VenueSectionEntity {

  @Id private UUID id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "venue_id", nullable = false)
  private VenueEntity venue;

  @Column(nullable = false, length = 100)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(name = "tier_type", nullable = false, length = 32)
  private SeatTierType tierType;

  @Column(name = "base_price_minor_units", nullable = false)
  private long basePriceMinorUnits;

  @Column(nullable = false, length = 3)
  private String currency;

  @Column(name = "color_hex", nullable = false, length = 16)
  private String colorHex;

  @Column(name = "display_order", nullable = false)
  private int displayOrder;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private SectionKind kind;

  @Column(name = "ga_capacity")
  private Integer gaCapacity;

  protected VenueSectionEntity() {}

  public VenueSectionEntity(
      UUID id,
      VenueEntity venue,
      String name,
      SeatTierType tierType,
      long basePriceMinorUnits,
      String currency,
      String colorHex,
      int displayOrder,
      SectionKind kind,
      Integer gaCapacity) {
    this.id = id;
    this.venue = venue;
    this.name = name;
    this.tierType = tierType;
    this.basePriceMinorUnits = basePriceMinorUnits;
    this.currency = currency;
    this.colorHex = colorHex;
    this.displayOrder = displayOrder;
    this.kind = kind;
    this.gaCapacity = gaCapacity;
  }

  public UUID getId() {
    return id;
  }

  public VenueEntity getVenue() {
    return venue;
  }

  public String getName() {
    return name;
  }

  public SeatTierType getTierType() {
    return tierType;
  }

  public long getBasePriceMinorUnits() {
    return basePriceMinorUnits;
  }

  public String getCurrency() {
    return currency;
  }

  public String getColorHex() {
    return colorHex;
  }

  public int getDisplayOrder() {
    return displayOrder;
  }

  public SectionKind getKind() {
    return kind;
  }

  public Integer getGaCapacity() {
    return gaCapacity;
  }
}
