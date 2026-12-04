package com.showpass.infrastructure.persistence.entity;

import com.showpass.domain.model.ShowtimeStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "showtimes")
public class ShowtimeEntity {

  @Id private UUID id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "event_id", nullable = false)
  private EventEntity event;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "venue_id", nullable = false)
  private VenueEntity venue;

  @Column(name = "start_time", nullable = false)
  private Instant startTime;

  @Column(name = "end_time", nullable = false)
  private Instant endTime;

  @Column(name = "booking_opens_at", nullable = false)
  private Instant bookingOpensAt;

  @Column(name = "dynamic_pricing_enabled", nullable = false)
  private boolean dynamicPricingEnabled;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 32)
  private ShowtimeStatus status;

  @Column(name = "ga_available_count", nullable = false)
  private int gaAvailableCount;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected ShowtimeEntity() {}

  public ShowtimeEntity(
      UUID id,
      EventEntity event,
      VenueEntity venue,
      Instant startTime,
      Instant endTime,
      Instant bookingOpensAt,
      boolean dynamicPricingEnabled,
      ShowtimeStatus status,
      int gaAvailableCount,
      Instant createdAt) {
    this.id = id;
    this.event = event;
    this.venue = venue;
    this.startTime = startTime;
    this.endTime = endTime;
    this.bookingOpensAt = bookingOpensAt;
    this.dynamicPricingEnabled = dynamicPricingEnabled;
    this.status = status;
    this.gaAvailableCount = gaAvailableCount;
    this.createdAt = createdAt;
  }

  public UUID getId() {
    return id;
  }

  public EventEntity getEvent() {
    return event;
  }

  public VenueEntity getVenue() {
    return venue;
  }

  public Instant getStartTime() {
    return startTime;
  }

  public Instant getEndTime() {
    return endTime;
  }

  public Instant getBookingOpensAt() {
    return bookingOpensAt;
  }

  public boolean isDynamicPricingEnabled() {
    return dynamicPricingEnabled;
  }

  public ShowtimeStatus getStatus() {
    return status;
  }

  public int getGaAvailableCount() {
    return gaAvailableCount;
  }
}
